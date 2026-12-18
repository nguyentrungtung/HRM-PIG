package vn.hrmpig.employee.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.hrmpig.employee.CompanyHeadcountStats;
import vn.hrmpig.employee.ContractType;
import vn.hrmpig.employee.EmployeeDashboardStats;
import vn.hrmpig.employee.UnitHeadcountStats;
import vn.hrmpig.employee.internal.dto.HeadcountRows.AssignmentRow;
import vn.hrmpig.employee.internal.dto.HeadcountRows.ContractRow;
import vn.hrmpig.employee.internal.dto.HeadcountRows.EmployeeRow;
import vn.hrmpig.employee.internal.repository.AssignmentRepository;
import vn.hrmpig.employee.internal.repository.ContractRepository;
import vn.hrmpig.employee.internal.repository.EmployeeRepository;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.CurrentAccess;
import vn.hrmpig.identity.DataScope;
import vn.hrmpig.identity.DataScope.CompanyReach;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.organization.UnitSummary;

/** Unit tests for {@link EmployeeReportingQueryService} (TASK-094 TC-09). */
class EmployeeReportingQueryServiceTest {

  private static final LocalDate START = LocalDate.of(2026, 12, 1);
  private static final LocalDate END = LocalDate.of(2026, 12, 31);
  private static final LocalDate AS_OF = LocalDate.of(2026, 12, 15);

  private final EmployeeRepository employees = mock(EmployeeRepository.class);
  private final AssignmentRepository assignments = mock(AssignmentRepository.class);
  private final ContractRepository contracts = mock(ContractRepository.class);
  private final OrganizationFacade organization = mock(OrganizationFacade.class);
  private final CurrentAccess currentAccess = mock(CurrentAccess.class);
  private final EmployeeReportingQueryService service =
      new EmployeeReportingQueryService(
          employees, assignments, contracts, organization, currentAccess);

  @Test
  void returnsEmptyWithoutQueryingRepositoriesWhenCompanyIdsEmpty() {
    assertThat(service.headcountStats(List.of(), START, END, AS_OF)).isEmpty();
    EmployeeDashboardStats emptyDash =
        service.hrDashboardStats(
            new EmployeeDashboardStats.DashboardQuery(
                Set.of(), Set.of(), START, END, AS_OF, AS_OF, 30, 10));
    assertThat(emptyDash.closing()).isZero();
    assertThat(emptyDash.monthlyTrend()).hasSize(6);
    verifyNoInteractions(employees, assignments, contracts);
  }

  @Test
  void groupsRowsAcrossCompaniesAndFiltersByUnitAndSelfScope() {
    UUID companyA = UUID.randomUUID();
    UUID companyB = UUID.randomUUID();
    UUID unitVisible = UUID.randomUUID();
    UUID unitHidden = UUID.randomUUID();
    UUID empInUnit = UUID.randomUUID();
    UUID empSelf = UUID.randomUUID();
    UUID empHidden = UUID.randomUUID();
    UUID empCompanyB = UUID.randomUUID();
    UUID callerAccount = UUID.randomUUID();

    Set<UUID> companyIds = Set.of(companyA, companyB);
    when(employees.findHeadcountRows(companyIds))
        .thenReturn(
            List.of(
                new EmployeeRow(
                    companyA,
                    empInUnit,
                    unitVisible,
                    UUID.randomUUID(),
                    LocalDate.of(2025, 1, 1),
                    null),
                new EmployeeRow(
                    companyA, empSelf, unitHidden, callerAccount, LocalDate.of(2025, 1, 1), null),
                new EmployeeRow(
                    companyA,
                    empHidden,
                    unitHidden,
                    UUID.randomUUID(),
                    LocalDate.of(2025, 1, 1),
                    null),
                new EmployeeRow(
                    companyB,
                    empCompanyB,
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    LocalDate.of(2025, 1, 1),
                    null)));
    when(assignments.findPrimaryRows(companyIds))
        .thenReturn(
            List.of(
                new AssignmentRow(
                    companyA, empInUnit, unitVisible, LocalDate.of(2025, 1, 1), null)));
    when(contracts.findContractRows(companyIds))
        .thenReturn(
            List.of(
                new ContractRow(
                    companyA,
                    empInUnit,
                    ContractType.INDEFINITE,
                    LocalDate.of(2025, 1, 1),
                    null,
                    null),
                new ContractRow(
                    companyB,
                    empCompanyB,
                    ContractType.PROBATION,
                    LocalDate.of(2025, 1, 1),
                    LocalDate.of(2027, 1, 1),
                    null)));

    CallerAccess unitAndSelfCaller =
        new CallerAccess(
            callerAccount,
            "u@hrm.local",
            false,
            Map.of(),
            new DataScope(
                false, Map.of(companyA, new CompanyReach(false, Set.of(unitVisible), true))));
    when(currentAccess.get()).thenReturn(Optional.of(unitAndSelfCaller));

    List<CompanyHeadcountStats> stats =
        service.headcountStats(List.of(companyA, companyB), START, END, AS_OF);

    assertThat(stats).hasSize(2);
    CompanyHeadcountStats a = stats.get(0);
    assertThat(a.companyId()).isEqualTo(companyA);
    assertThat(a.closing()).isEqualTo(2); // empInUnit (UNIT) + empSelf (SELF); empHidden excluded
    assertThat(a.indefiniteContracts()).isEqualTo(1);
    CompanyHeadcountStats b = stats.get(1);
    assertThat(b.companyId()).isEqualTo(companyB);
    assertThat(b.closing()).isZero(); // caller has no reach in companyB
  }

  @Test
  void unitHeadcountStatsFiltersUnitsAndPeopleToCallerUnitScope() {
    UUID companyId = UUID.randomUUID();
    UUID unitVisible = UUID.randomUUID();
    UUID unitHidden = UUID.randomUUID();
    when(organization.units(companyId))
        .thenReturn(
            List.of(
                new UnitSummary(unitVisible, companyId, null, "U1", "Visible"),
                new UnitSummary(unitHidden, companyId, null, "U2", "Hidden")));
    when(assignments.findPrimaryRows(Set.of(companyId))).thenReturn(List.of());
    when(employees.findHeadcountRows(Set.of(companyId)))
        .thenReturn(
            List.of(
                new EmployeeRow(
                    companyId,
                    UUID.randomUUID(),
                    unitVisible,
                    null,
                    LocalDate.of(2025, 1, 1),
                    null),
                new EmployeeRow(
                    companyId,
                    UUID.randomUUID(),
                    unitHidden,
                    null,
                    LocalDate.of(2025, 1, 1),
                    null)));
    when(contracts.findContractRows(Set.of(companyId))).thenReturn(List.of());
    CallerAccess caller =
        new CallerAccess(
            UUID.randomUUID(),
            "mgr@hrm.local",
            false,
            Map.of(),
            new DataScope(
                false, Map.of(companyId, new CompanyReach(false, Set.of(unitVisible), false))));
    when(currentAccess.get()).thenReturn(Optional.of(caller));

    List<UnitHeadcountStats> units = service.unitHeadcountStats(companyId, START, END, AS_OF);

    assertThat(units).hasSize(1);
    assertThat(units.get(0).unitId()).isEqualTo(unitVisible);
    assertThat(units.get(0).closing()).isEqualTo(1);
  }
}
