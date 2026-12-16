package vn.hrmpig.organization.internal.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import vn.hrmpig.organization.UnitHeadDirectory;
import vn.hrmpig.organization.UnitMembershipCounter;
import vn.hrmpig.organization.internal.dto.OrgChartResponse;
import vn.hrmpig.organization.internal.dto.OrgChartResponse.CompanyNode;
import vn.hrmpig.organization.internal.dto.OrgChartResponse.UnitNode;
import vn.hrmpig.organization.internal.entity.Company;
import vn.hrmpig.organization.internal.entity.Unit;
import vn.hrmpig.organization.internal.repository.CompanyRepository;
import vn.hrmpig.organization.internal.repository.UnitRepository;
import vn.hrmpig.shared.tenant.CurrentTenant;
import vn.hrmpig.shared.tenant.TenantContext;

/**
 * Group-wide organization chart (US-29, BR-25, TASK-042). Runs outside {@code @Transactional} so
 * {@code wholeGroup} opens a fresh read-only connection with group-wide PostgreSQL RLS.
 */
@Service
public class OrgChartService {

  private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

  private final GroupService groups;
  private final CompanyRepository companies;
  private final UnitRepository units;
  private final List<UnitHeadDirectory> heads;
  private final List<UnitMembershipCounter> membershipCounters;
  private final CurrentTenant currentTenant;
  private final TransactionTemplate readOnlyTx;
  private final Clock clock;

  /** Wires repositories, cross-module SPIs, tenant context, transaction template, and clock. */
  @SuppressWarnings("PMD.ExcessiveParameterList")
  public OrgChartService(
      GroupService groups,
      CompanyRepository companies,
      UnitRepository units,
      List<UnitHeadDirectory> heads,
      List<UnitMembershipCounter> membershipCounters,
      CurrentTenant currentTenant,
      PlatformTransactionManager transactionManager,
      Clock clock) {
    this.groups = groups;
    this.companies = companies;
    this.units = units;
    this.heads = List.copyOf(heads);
    this.membershipCounters = List.copyOf(membershipCounters);
    this.currentTenant = currentTenant;
    this.readOnlyTx = new TransactionTemplate(transactionManager);
    this.readOnlyTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    this.readOnlyTx.setReadOnly(true);
    this.clock = clock;
  }

  /** Returns the group-wide organization chart, optionally filtered to {@code companyId}. */
  public OrgChartResponse get(UUID companyId) {
    return currentTenant.callAs(
        TenantContext.wholeGroup(groups.groupId()),
        () -> readOnlyTx.execute(status -> loadChart(companyId)));
  }

  private OrgChartResponse loadChart(UUID companyId) {
    List<Company> companyList =
        companyId == null
            ? companies.findAllByOrderByNameAsc()
            : companies.findById(companyId).map(List::of).orElse(List.of());
    if (companyList.isEmpty()) {
      return new OrgChartResponse(List.of(), List.of());
    }
    List<Unit> unitList =
        companyId == null
            ? units.findAllByOrderByNameAsc()
            : units.findByCompanyIdOrderByNameAsc(companyId);

    LocalDate today = LocalDate.now(clock.withZone(VN_ZONE));
    Map<UUID, String> headNames = resolveHeadNames(unitList, today);
    Map<UUID, Long> directCounts = resolveDirectCounts(unitList, today);
    Map<UUID, Long> totalCounts = rollUpTotals(unitList, directCounts);
    Map<UUID, Long> companyCounts = sumByCompany(unitList, directCounts);

    List<CompanyNode> companyNodes =
        companyList.stream()
            .map(c ->
                new CompanyNode(
                    c.getId(), c.getCode(), c.getName(), companyCounts.getOrDefault(c.getId(), 0L)))
            .toList();

    List<UnitNode> unitNodes =
        unitList.stream().map(u -> toUnitNode(u, headNames, directCounts, totalCounts)).toList();
    return new OrgChartResponse(companyNodes, unitNodes);
  }

  private Map<UUID, String> resolveHeadNames(List<Unit> unitList, LocalDate today) {
    List<UUID> headIds =
        unitList.stream().map(Unit::getHeadEmployeeId).filter(Objects::nonNull).distinct().toList();
    if (headIds.isEmpty()) {
      return Map.of();
    }
    Map<UUID, String> resolved = new HashMap<>();
    for (UnitHeadDirectory directory : heads) {
      resolved.putAll(directory.activeNames(headIds, today));
    }
    return resolved;
  }

  private Map<UUID, Long> resolveDirectCounts(List<Unit> unitList, LocalDate today) {
    if (unitList.isEmpty()) {
      return Map.of();
    }
    List<UUID> unitIds = unitList.stream().map(Unit::getId).toList();
    Map<UUID, Long> counts = new HashMap<>();
    for (UnitMembershipCounter counter : membershipCounters) {
      counter
          .countActiveByUnits(unitIds, today)
          .forEach((unitId, count) -> counts.merge(unitId, count, Long::sum));
    }
    return counts;
  }

  private static Map<UUID, Long> rollUpTotals(List<Unit> unitList, Map<UUID, Long> directCounts) {
    Map<UUID, List<UUID>> childrenByParent = new HashMap<>();
    for (Unit unit : unitList) {
      if (unit.getParentId() != null) {
        childrenByParent
            .computeIfAbsent(unit.getParentId(), ignored -> new ArrayList<>())
            .add(unit.getId());
      }
    }
    Map<UUID, Long> totals = new HashMap<>();
    for (Unit unit : unitList) {
      computeSubtreeTotal(unit.getId(), directCounts, childrenByParent, totals, new HashSet<>());
    }
    return totals;
  }

  private static long computeSubtreeTotal(
      UUID unitId,
      Map<UUID, Long> directCounts,
      Map<UUID, List<UUID>> childrenByParent,
      Map<UUID, Long> memo,
      Set<UUID> visiting) {
    Long cached = memo.get(unitId);
    if (cached != null) {
      return cached;
    }
    if (!visiting.add(unitId)) {
      return 0L;
    }
    long total = directCounts.getOrDefault(unitId, 0L);
    for (UUID childId : childrenByParent.getOrDefault(unitId, List.of())) {
      total += computeSubtreeTotal(childId, directCounts, childrenByParent, memo, visiting);
    }
    visiting.remove(unitId);
    memo.put(unitId, total);
    return total;
  }

  private static Map<UUID, Long> sumByCompany(
      Collection<Unit> unitList, Map<UUID, Long> directCounts) {
    Map<UUID, Long> totals = new HashMap<>();
    for (Unit unit : unitList) {
      totals.merge(unit.getCompanyId(), directCounts.getOrDefault(unit.getId(), 0L), Long::sum);
    }
    return totals;
  }

  private static UnitNode toUnitNode(
      Unit unit,
      Map<UUID, String> headNames,
      Map<UUID, Long> directCounts,
      Map<UUID, Long> totalCounts) {
    String activeHeadName =
        unit.getHeadEmployeeId() == null ? null : headNames.get(unit.getHeadEmployeeId());
    UUID activeHeadId = activeHeadName == null ? null : unit.getHeadEmployeeId();
    return new UnitNode(
        unit.getId(),
        unit.getCompanyId(),
        unit.getParentId(),
        unit.getCode(),
        unit.getName(),
        unit.getType(),
        activeHeadId,
        activeHeadName,
        directCounts.getOrDefault(unit.getId(), 0L),
        totalCounts.getOrDefault(unit.getId(), 0L));
  }
}
