package vn.hrmpig.asset.internal.service;

import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.asset.internal.dto.AssetEventResponse;
import vn.hrmpig.asset.internal.dto.AssetFilter;
import vn.hrmpig.asset.internal.dto.AssetResponse;
import vn.hrmpig.asset.internal.entity.Asset;
import vn.hrmpig.asset.internal.entity.AssetEvent;
import vn.hrmpig.asset.internal.entity.AssetType;
import vn.hrmpig.asset.internal.repository.AssetEventRepository;
import vn.hrmpig.asset.internal.repository.AssetRepository;
import vn.hrmpig.asset.internal.repository.AssetTypeRepository;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeProfile;
import vn.hrmpig.employee.EmployeeSummary;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.PageResponse;

/**
 * Read-only asset queries, filtering specification, history and response mapping (US-37, BR-31).
 */
@Service
public class AssetQueryService {

  /** Largest page: one page holds a whole label print (10 A4 sheets of 24). */
  static final int MAX_PAGE_SIZE = 240;

  private final AssetRepository assets;
  private final AssetTypeRepository types;
  private final AssetEventRepository events;
  private final AssetGuard guard;
  private final EmployeeFacade employees;

  AssetQueryService(
      AssetRepository assets,
      AssetTypeRepository types,
      AssetEventRepository events,
      AssetGuard guard,
      EmployeeFacade employees) {
    this.assets = assets;
    this.types = types;
    this.events = events;
    this.guard = guard;
    this.employees = employees;
  }

  /** One page of a company's assets, sorted by code. */
  @Transactional(readOnly = true)
  public PageResponse<AssetResponse> list(UUID companyId, AssetFilter filter, int page, int size) {
    guard.require(companyId, Action.VIEW);
    if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
      throw new BusinessException(
          AssetErrorCode.ASSET_INVALID_PAGE, "page >= 0 and 1 <= size <= " + MAX_PAGE_SIZE);
    }
    Page<Asset> found =
        assets.findAll(
            matching(companyId, filter), PageRequest.of(page, size, Sort.by("code").ascending()));
    Function<Asset, AssetResponse> mapper = mapperFor(companyId, found.getContent());
    return PageResponse.from(found.map(mapper));
  }

  /** One asset; another company's asset is not found (row-level security). */
  @Transactional(readOnly = true)
  public AssetResponse get(UUID id) {
    Asset asset = find(id);
    guard.require(asset.getCompanyId(), Action.VIEW);
    return toResponse(asset);
  }

  /** History of an asset, newest first. */
  @Transactional(readOnly = true)
  public List<AssetEventResponse> history(UUID id) {
    Asset asset = find(id);
    guard.require(asset.getCompanyId(), Action.VIEW);
    List<AssetEvent> rows = events.findByAssetIdOrderByCreatedAtDescIdDesc(id);
    Map<UUID, String> names = new HashMap<>();
    for (AssetEvent e : rows) {
      if (e.getHolderEmployeeId() != null) {
        names.computeIfAbsent(
            e.getHolderEmployeeId(),
            k -> employees.summary(k).map(EmployeeSummary::fullName).orElse(null));
      }
    }
    return rows.stream()
        .map(e ->
            new AssetEventResponse(
                e.getId(),
                e.getAction(),
                e.getStatus(),
                e.getHolderEmployeeId(),
                e.getHolderEmployeeId() == null ? null : names.get(e.getHolderEmployeeId()),
                e.getLocationUnitId(),
                e.getLocationNote(),
                e.getCondition(),
                e.getEventDate(),
                e.getActorEmail(),
                e.getNote(),
                e.getCreatedAt()))
        .toList();
  }

  /** Assets held by the employee record linked to the caller's account. */
  @Transactional(readOnly = true)
  public List<AssetResponse> mine() {
    final CallerAccess caller = guard.caller();
    Optional<EmployeeProfile> me = employees.profileByAccount(caller.accountId());
    if (me.isEmpty()) {
      return List.of();
    }
    List<Asset> held = assets.findByHolderEmployeeIdOrderByCodeAsc(me.get().id());
    return held.stream().map(this::toResponse).toList();
  }

  /** Loads an asset by id or throws 404 {@code ASSET_NOT_FOUND}. */
  Asset find(UUID id) {
    return assets
        .findById(id)
        .orElseThrow(
            () -> new BusinessException(AssetErrorCode.ASSET_NOT_FOUND, "Asset not found"));
  }

  /** Maps a single asset with its type name and current holder summary. */
  AssetResponse toResponse(Asset asset) {
    return mapperFor(asset.getCompanyId(), List.of(asset)).apply(asset);
  }

  static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }

  /** Maps a batch with one lookup of type names and holders. */
  private Function<Asset, AssetResponse> mapperFor(UUID companyId, List<Asset> batch) {
    Map<UUID, String> typeNames =
        types.findAllById(batch.stream().map(Asset::getTypeId).collect(Collectors.toSet())).stream()
            .collect(Collectors.toMap(AssetType::getId, AssetType::getName));
    Set<UUID> holderIds =
        batch.stream()
            .map(Asset::getHolderEmployeeId)
            .filter(Objects::nonNull)
            .collect(Collectors.toSet());
    Map<UUID, EmployeeSummary> holders = holdersOf(companyId, holderIds);
    return asset -> {
      EmployeeSummary holder =
          asset.getHolderEmployeeId() == null ? null : holders.get(asset.getHolderEmployeeId());
      return new AssetResponse(
          asset.getId(),
          asset.getCompanyId(),
          asset.getTypeId(),
          typeNames.getOrDefault(asset.getTypeId(), ""),
          asset.getCode(),
          asset.getName(),
          asset.getSerial(),
          asset.getValue(),
          asset.getPurchaseDate(),
          asset.getSupplier(),
          asset.getStatus(),
          asset.getHolderEmployeeId(),
          holder == null ? null : holder.fullName(),
          holder == null ? null : holder.code(),
          asset.getLocationUnitId(),
          asset.getLocationNote(),
          asset.getSince(),
          asset.getPhotoAttachmentId() != null,
          asset.getNote(),
          asset.getSourceRef(),
          asset.getVersion());
    };
  }

  /** Holders by id: one company lookup for a large batch, else one lookup each. */
  private Map<UUID, EmployeeSummary> holdersOf(UUID companyId, Set<UUID> holderIds) {
    Map<UUID, EmployeeSummary> holders = new HashMap<>();
    if (holderIds.size() > 3) {
      employees.activeEmployees(companyId).stream()
          .filter(s -> holderIds.contains(s.id()))
          .forEach(s -> holders.put(s.id(), s));
    }
    holderIds.stream()
        .filter(id -> !holders.containsKey(id))
        .forEach(id -> employees.summary(id).ifPresent(s -> holders.put(id, s)));
    return holders;
  }

  private static Specification<Asset> matching(UUID companyId, AssetFilter f) {
    return (root, query, cb) -> {
      List<Predicate> where = new ArrayList<>();
      where.add(cb.equal(root.get("companyId"), companyId));
      if (f.typeId() != null) {
        where.add(cb.equal(root.get("typeId"), f.typeId()));
      }
      if (f.status() != null) {
        where.add(cb.equal(root.get("status"), f.status()));
      }
      if (f.unitId() != null) {
        where.add(cb.equal(root.get("locationUnitId"), f.unitId()));
      }
      if (f.holderEmployeeId() != null) {
        where.add(cb.equal(root.get("holderEmployeeId"), f.holderEmployeeId()));
      }
      if (f.ids() != null && !f.ids().isEmpty()) {
        where.add(root.get("id").in(f.ids()));
      }
      String q = blankToNull(f.q());
      if (q != null) {
        String like =
            "%"
                + q.toLowerCase(Locale.ROOT)
                    .replace("\\", "\\\\")
                    .replace("%", "\\%")
                    .replace("_", "\\_")
                + "%";
        where.add(
            cb.or(
                cb.like(cb.lower(root.get("code")), like, '\\'),
                cb.like(cb.lower(root.get("name")), like, '\\'),
                cb.like(cb.lower(root.get("serial")), like, '\\')));
      }
      return cb.and(where.toArray(Predicate[]::new));
    };
  }
}
