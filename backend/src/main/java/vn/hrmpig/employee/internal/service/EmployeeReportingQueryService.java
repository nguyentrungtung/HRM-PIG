package vn.hrmpig.employee.internal.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.employee.CompanyHeadcountStats;
import vn.hrmpig.employee.EmployeeDashboardStats;
import vn.hrmpig.employee.UnitHeadcountStats;
import vn.hrmpig.employee.internal.dto.HeadcountRows.AssignmentRow;
import vn.hrmpig.employee.internal.dto.HeadcountRows.ContractRow;
import vn.hrmpig.employee.internal.dto.HeadcountRows.DashboardEmployeeRow;
import vn.hrmpig.employee.internal.dto.HeadcountRows.EmployeeRow;
import vn.hrmpig.employee.internal.entity.EmploymentContract;
import vn.hrmpig.employee.internal.repository.AssignmentRepository;
import vn.hrmpig.employee.internal.repository.ContractRepository;
import vn.hrmpig.employee.internal.repository.EmployeeRepository;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.CurrentAccess;
import vn.hrmpig.identity.DataScope.CompanyReach;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.organization.UnitSummary;

/** Read-only headcount and HR dashboard aggregation queries for {@link EmployeeFacadeImpl}. */
@Service
class EmployeeReportingQueryService {

  private final EmployeeRepository employees;
  private final AssignmentRepository assignments;
  private final ContractRepository contracts;
  private final OrganizationFacade organization;
  private final CurrentAccess currentAccess;

  EmployeeReportingQueryService(
      EmployeeRepository employees,
      AssignmentRepository assignments,
      ContractRepository contracts,
      OrganizationFacade organization,
      CurrentAccess currentAccess) {
    this.employees = employees;
    this.assignments = assignments;
    this.contracts = contracts;
    this.organization = organization;
    this.currentAccess = currentAccess;
  }

  @Transactional(readOnly = true)
  public List<CompanyHeadcountStats> headcountStats(
      Collection<UUID> companyIds, LocalDate start, LocalDate end, LocalDate asOf) {
    if (companyIds == null || companyIds.isEmpty()) {
      return List.of();
    }
    Set<UUID> ids = new LinkedHashSet<>(companyIds);
    Map<UUID, List<EmployeeRow>> empByComp =
        groupByCompany(employees.findHeadcountRows(ids), EmployeeRow::companyId);
    Map<UUID, List<AssignmentRow>> assignByComp =
        groupByCompany(assignments.findPrimaryRows(ids), AssignmentRow::companyId);
    Map<UUID, List<ContractRow>> contractByComp =
        groupByCompany(contracts.findContractRows(ids), ContractRow::companyId);
    Optional<CallerAccess> caller = currentAccess.get();

    List<CompanyHeadcountStats> out = new ArrayList<>(ids.size());
    for (UUID cid : ids) {
      List<AssignmentRow> companyAssignments = assignByComp.getOrDefault(cid, List.of());
      List<EmployeeRow> visiblePeople =
          filterByCallerScope(
              cid,
              empByComp.getOrDefault(cid, List.of()),
              companyAssignments,
              end,
              caller.orElse(null));
      HeadcountCalculator.CompanyResult r =
          HeadcountCalculator.computeCompany(
              visiblePeople,
              companyAssignments,
              contractByComp.getOrDefault(cid, List.of()),
              start,
              end,
              asOf);
      out.add(
          new CompanyHeadcountStats(
              cid,
              r.opening(),
              r.joined(),
              r.left(),
              r.closing(),
              r.expiringContracts(),
              r.probationContracts(),
              r.fixedTermContracts(),
              r.indefiniteContracts(),
              r.noContractCount()));
    }
    return List.copyOf(out);
  }

  @Transactional(readOnly = true)
  public EmployeeDashboardStats hrDashboardStats(EmployeeDashboardStats.DashboardQuery query) {
    Set<UUID> companyIds = query.companyIds();
    if (companyIds == null || companyIds.isEmpty()) {
      return new EmployeeDashboardStats(
          0,
          0,
          0,
          0,
          0,
          0,
          0,
          0,
          0,
          0,
          0,
          List.of(),
          0,
          List.of(),
          0,
          List.of(),
          DashboardStatsCalculator.emptyTrend(query.start()));
    }
    List<DashboardEmployeeRow> empRows = employees.findDashboardRows(companyIds);
    List<AssignmentRow> assignRows = assignments.findPrimaryRows(companyIds);
    List<ContractRow> contractRows = contracts.findContractRows(companyIds);
    LocalDate today = query.today();
    LocalDate expiryEnd = today.plusDays(Math.max(0, query.expiringWithinDays()));
    List<EmploymentContract> endingContracts =
        contracts.findEndingBetween(companyIds, today, expiryEnd);
    CallerAccess caller = currentAccess.get().orElse(null);
    return DashboardStatsCalculator.compute(
        query, empRows, assignRows, contractRows, endingContracts, caller);
  }

  @Transactional(readOnly = true)
  public List<UnitHeadcountStats> unitHeadcountStats(
      UUID companyId, LocalDate start, LocalDate end, LocalDate asOf) {
    List<UnitSummary> companyUnits = organization.units(companyId);
    if (companyUnits.isEmpty()) {
      return List.of();
    }
    Set<UUID> cidSet = Set.of(companyId);
    List<AssignmentRow> companyAssignments = assignments.findPrimaryRows(cidSet);
    CallerAccess caller = currentAccess.get().orElse(null);
    List<EmployeeRow> visiblePeople =
        filterByCallerScope(
            companyId, employees.findHeadcountRows(cidSet), companyAssignments, end, caller);
    List<UUID> visibleUnitIds = visibleUnitIds(companyId, companyUnits, caller);
    Map<UUID, HeadcountCalculator.CompanyResult> byUnit =
        HeadcountCalculator.computeUnits(
            visibleUnitIds,
            visiblePeople,
            companyAssignments,
            contracts.findContractRows(cidSet),
            new HeadcountCalculator.Period(start, end, asOf));
    return byUnit.entrySet().stream()
        .map(entry -> {
          HeadcountCalculator.CompanyResult r = entry.getValue();
          return new UnitHeadcountStats(
              entry.getKey(),
              r.opening(),
              r.joined(),
              r.left(),
              r.closing(),
              r.expiringContracts(),
              r.probationContracts(),
              r.fixedTermContracts(),
              r.indefiniteContracts(),
              r.noContractCount());
        })
        .toList();
  }

  private static List<EmployeeRow> filterByCallerScope(
      UUID companyId,
      List<EmployeeRow> people,
      List<AssignmentRow> companyAssignments,
      LocalDate end,
      CallerAccess caller) {
    if (caller == null || caller.systemAdmin() || caller.scope().wholeGroup()) {
      return people;
    }
    CompanyReach reach = caller.scope().companies().get(companyId);
    if (reach == null) {
      return List.of();
    }
    if (reach.wholeCompany()) {
      return people;
    }
    Map<UUID, List<AssignmentRow>> primariesByEmp = new HashMap<>();
    for (AssignmentRow row : companyAssignments) {
      primariesByEmp.computeIfAbsent(row.employeeId(), k -> new ArrayList<>()).add(row);
    }
    return people.stream()
        .filter(e -> {
          UUID unitId =
              HeadcountCalculator.resolveUnitAt(
                  e, primariesByEmp.getOrDefault(e.id(), List.of()), end);
          return reach.unitIds().contains(unitId)
              || (reach.self() && caller.accountId().equals(e.accountId()));
        })
        .toList();
  }

  private static List<UUID> visibleUnitIds(
      UUID companyId, List<UnitSummary> companyUnits, CallerAccess caller) {
    if (caller == null || caller.systemAdmin() || caller.scope().wholeGroup()) {
      return companyUnits.stream().map(UnitSummary::id).toList();
    }
    CompanyReach reach = caller.scope().companies().get(companyId);
    if (reach == null) {
      return List.of();
    }
    if (reach.wholeCompany()) {
      return companyUnits.stream().map(UnitSummary::id).toList();
    }
    return companyUnits.stream()
        .map(UnitSummary::id)
        .filter(id -> reach.unitIds().contains(id))
        .toList();
  }

  private static <T> Map<UUID, List<T>> groupByCompany(
      List<T> rows, Function<T, UUID> companyIdOf) {
    Map<UUID, List<T>> map = new HashMap<>();
    for (T row : rows) {
      map.computeIfAbsent(companyIdOf.apply(row), k -> new ArrayList<>()).add(row);
    }
    return map;
  }
}
