package vn.hrmpig.organization.internal.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.organization.UnitHeadDirectory;
import vn.hrmpig.organization.UnitMembershipCounter;
import vn.hrmpig.organization.UnitTreeChanged;
import vn.hrmpig.organization.internal.dto.UnitRequest;
import vn.hrmpig.organization.internal.dto.UnitResponse;
import vn.hrmpig.organization.internal.entity.Company;
import vn.hrmpig.organization.internal.entity.Unit;
import vn.hrmpig.organization.internal.repository.UnitRepository;
import vn.hrmpig.organization.internal.service.tree.UnitPaths;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;
import vn.hrmpig.shared.StaleEdits;

/** The unit tree of a company: add, edit, move, delete (US-01 AC4–AC7). */
@Service
public class UnitService {

  private static final UUID NO_ID = new UUID(0L, 0L);

  private final UnitRepository units;
  private final CompanyService companies;
  private final OrganizationCache cache;
  private final List<UnitMembershipCounter> membershipCounters;
  private final List<UnitHeadDirectory> heads;
  private final ApplicationEventPublisher events;

  /**
   * Wires the repository, the company lookup, cache proxy, every employee counter, the head
   * validators and the event publisher.
   */
  @SuppressWarnings("PMD.ExcessiveParameterList")
  public UnitService(
      UnitRepository units,
      CompanyService companies,
      OrganizationCache cache,
      List<UnitMembershipCounter> membershipCounters,
      List<UnitHeadDirectory> heads,
      ApplicationEventPublisher events) {
    this.units = units;
    this.companies = companies;
    this.cache = cache;
    this.membershipCounters = List.copyOf(membershipCounters);
    this.heads = List.copyOf(heads);
    this.events = events;
  }

  /** Every unit of a visible company (org_unit fields cached; head names resolved outside). */
  @Transactional(readOnly = true)
  public List<UnitResponse> list(UUID companyId) {
    companies.load(companyId);
    List<OrganizationCache.CachedUnit> found = cache.loadUnitTree(companyId).items();
    Map<UUID, String> names =
        headNames(
            found.stream()
                .map(OrganizationCache.CachedUnit::headEmployeeId)
                .filter(Objects::nonNull)
                .distinct()
                .toList());
    return found.stream().map(unit -> toResponse(unit, names)).toList();
  }

  /** Adds a unit under {@code request.parentId()} of the same company (AC4, AC5). */
  @Transactional
  public UnitResponse create(UUID companyId, UnitRequest request) {
    Company company = companies.lockForTreeChange(companyId);
    if (request.parentId() != null) {
      parentIn(companyId, request.parentId());
    }
    String code = request.code().strip();
    checkCode(companyId, code, NO_ID);
    Unit unit =
        new Unit(
            company.getGroupId(),
            companyId,
            request.parentId(),
            code,
            request.name().strip(),
            request.type());
    unit.appointHead(checkedHead(companyId, request.headEmployeeId()));
    UnitResponse created = toResponse(units.saveAndFlush(unit));
    cache.evictUnitTree(companyId);
    events.publishEvent(new UnitTreeChanged(companyId));
    return created;
  }

  /** Changes code, name, type and head of a unit. */
  @Transactional
  public UnitResponse update(UUID id, UnitRequest request) {
    Unit unit = load(id);
    StaleEdits.check(request.version(), unit.getVersion());
    String code = request.code().strip();
    checkCode(unit.getCompanyId(), code, id);
    unit.rename(code, request.name().strip(), request.type());
    unit.appointHead(checkedHead(unit.getCompanyId(), request.headEmployeeId()));
    UnitResponse updated = toResponse(units.saveAndFlush(unit));
    cache.evictUnitTree(unit.getCompanyId());
    return updated;
  }

  /**
   * Moves a unit with its whole subtree under {@code newParentId} ({@code null} = top level). The
   * new parent may not be the unit itself or one of its descendants (AC7).
   */
  @Transactional
  public UnitResponse move(UUID id, UUID newParentId) {
    UUID companyId =
        units
            .findCompanyIdById(id)
            .orElseThrow(() -> new BusinessException(CommonErrorCode.NOT_FOUND, "Unit not found"));
    companies.lockForTreeChange(companyId); // paths read below are current until commit
    Unit unit = load(id);
    String oldPath = unit.getUnitPath();
    String newParentPath = null;
    if (newParentId != null) {
      Unit parent = parentIn(unit.getCompanyId(), newParentId);
      if (UnitPaths.isSelfOrDescendant(parent.getUnitPath(), oldPath)) {
        throw new BusinessException(
            OrganizationErrorCode.UNIT_INVALID_PARENT,
            "A unit cannot be moved under itself or its sub-units");
      }
      newParentPath = parent.getUnitPath();
    }
    unit.moveTo(newParentId);
    units.rebaseSubtree(unit.getCompanyId(), oldPath, UnitPaths.child(newParentPath, id));
    cache.evictUnitTree(companyId);
    events.publishEvent(new UnitTreeChanged(companyId));
    return toResponse(load(id));
  }

  /** Deletes an empty unit: no sub-units and no employees (AC6). */
  @Transactional
  public void delete(UUID id) {
    Unit unit = load(id);
    if (units.existsByParentId(id)) {
      throw new BusinessException(
          OrganizationErrorCode.UNIT_HAS_CHILDREN, "The unit still has sub-units");
    }
    long employees = membershipCounters.stream().mapToLong(c -> c.countEmployees(id)).sum();
    if (employees > 0) {
      throw new BusinessException(
          OrganizationErrorCode.UNIT_HAS_EMPLOYEES,
          "The unit still has " + employees + " employees",
          Map.of("employeeCount", employees));
    }
    units.delete(unit);
    cache.evictUnitTree(unit.getCompanyId());
    events.publishEvent(new UnitTreeChanged(unit.getCompanyId()));
  }

  private Unit load(UUID id) {
    return units
        .findById(id)
        .orElseThrow(() -> new BusinessException(CommonErrorCode.NOT_FOUND, "Unit not found"));
  }

  private Unit parentIn(UUID companyId, UUID parentId) {
    return units
        .findById(parentId)
        .filter(parent -> parent.getCompanyId().equals(companyId))
        .orElseThrow(() ->
            new BusinessException(
                OrganizationErrorCode.UNIT_INVALID_PARENT, "Parent unit not found in the company"));
  }

  /** The head when it is a working employee of the company (AC9); null stays null. */
  private UUID checkedHead(UUID companyId, UUID headEmployeeId) {
    if (headEmployeeId == null) {
      return null;
    }
    boolean valid =
        !heads.isEmpty() && heads.stream().allMatch(v -> v.mayHead(companyId, headEmployeeId));
    if (!valid) {
      throw new BusinessException(
          OrganizationErrorCode.UNIT_INVALID_HEAD,
          "The head must be a working employee of the company");
    }
    return headEmployeeId;
  }

  private void checkCode(UUID companyId, String code, UUID exceptId) {
    if (units.existsByCompanyIdAndCodeIgnoreCaseAndIdNot(companyId, code, exceptId)) {
      throw new BusinessException(OrganizationErrorCode.UNIT_CODE_EXISTS, "Mã đơn vị đã tồn tại");
    }
  }

  private Map<UUID, String> headNames(List<UUID> employeeIds) {
    if (employeeIds.isEmpty()) {
      return Map.of();
    }
    Map<UUID, String> names = new HashMap<>();
    heads.forEach(directory -> names.putAll(directory.names(employeeIds)));
    return names;
  }

  private UnitResponse toResponse(Unit unit) {
    UUID head = unit.getHeadEmployeeId();
    return toResponse(unit, head == null ? Map.of() : headNames(List.of(head)));
  }

  private static UnitResponse toResponse(
      OrganizationCache.CachedUnit unit, Map<UUID, String> headNames) {
    return new UnitResponse(
        unit.id(),
        unit.companyId(),
        unit.parentId(),
        unit.code(),
        unit.name(),
        unit.type(),
        unit.headEmployeeId(),
        unit.headEmployeeId() == null ? null : headNames.get(unit.headEmployeeId()),
        unit.version());
  }

  private static UnitResponse toResponse(Unit unit, Map<UUID, String> headNames) {
    return new UnitResponse(
        unit.getId(),
        unit.getCompanyId(),
        unit.getParentId(),
        unit.getCode(),
        unit.getName(),
        unit.getType(),
        unit.getHeadEmployeeId(),
        unit.getHeadEmployeeId() == null ? null : headNames.get(unit.getHeadEmployeeId()),
        unit.getVersion());
  }
}
