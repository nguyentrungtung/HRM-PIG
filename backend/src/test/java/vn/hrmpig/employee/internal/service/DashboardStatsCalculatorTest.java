package vn.hrmpig.employee.internal.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.hrmpig.employee.ContractType;
import vn.hrmpig.employee.EmployeeDashboardStats;
import vn.hrmpig.employee.EmployeeDashboardStats.DashboardQuery;
import vn.hrmpig.employee.EmployeeDashboardStats.MonthlyTrendPoint;
import vn.hrmpig.employee.EmployeeStatus;
import vn.hrmpig.employee.Gender;
import vn.hrmpig.employee.internal.dto.HeadcountRows.AssignmentRow;
import vn.hrmpig.employee.internal.dto.HeadcountRows.ContractRow;
import vn.hrmpig.employee.internal.dto.HeadcountRows.DashboardEmployeeRow;
import vn.hrmpig.employee.internal.entity.EmploymentContract;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.DataScope;
import vn.hrmpig.identity.DataScope.CompanyReach;

/**
 * Unit tests for boundary dates, null-safe DOB, and 10-item capping in DashboardStatsCalculator.
 */
class DashboardStatsCalculatorTest {

  @Test
  void handlesMarchBoundariesNullDobExpiryWindowAndCapping() {
    UUID groupId = UUID.randomUUID();
    UUID companyId = UUID.randomUUID();
    UUID unitA = UUID.randomUUID();
    final UUID unitTwo = UUID.randomUUID();
    final LocalDate start = LocalDate.of(2027, 3, 1);
    final LocalDate end = LocalDate.of(2027, 3, 31);
    final LocalDate today = LocalDate.of(2027, 3, 15);
    final LocalDate asOf = LocalDate.of(2027, 3, 15);

    List<DashboardEmployeeRow> people = new ArrayList<>();
    List<ContractRow> contractRows = new ArrayList<>();
    List<EmploymentContract> endingContracts = new ArrayList<>();

    // 1. Joined 01/03, left 31/03 -> joined=1, left=1, closing=0
    UUID leaverId = UUID.randomUUID();
    people.add(
        new DashboardEmployeeRow(
            companyId,
            leaverId,
            unitA,
            null,
            "NV-L",
            "Nhân viên Nghỉ",
            Gender.MALE,
            LocalDate.of(1990, 3, 31),
            LocalDate.of(2027, 3, 1),
            LocalDate.of(2027, 3, 31),
            EmployeeStatus.ACTIVE));

    // 2. Null dateOfBirth (TASK-073 pseudonymized compatibility) -> no NPE
    UUID nullDobId = UUID.randomUUID();
    people.add(
        new DashboardEmployeeRow(
            companyId,
            nullDobId,
            unitA,
            null,
            "NV-NULL",
            "Nhân viên Bút danh",
            Gender.OTHER,
            null,
            LocalDate.of(2027, 2, 1),
            null,
            EmployeeStatus.ACTIVE));

    // 3. 12 active employees in unitA with March birthdays (including day 31) and contracts ending
    // at today+30
    for (int i = 1; i <= 12; i++) {
      UUID empId = UUID.randomUUID();
      int day = i == 12 ? 31 : i;
      people.add(
          new DashboardEmployeeRow(
              companyId,
              empId,
              unitA,
              null,
              String.format("NV-%02d", i),
              "Nhân viên " + i,
              i % 2 == 0 ? Gender.FEMALE : Gender.MALE,
              LocalDate.of(1995, 3, day),
              LocalDate.of(2026, 1, 1),
              null,
              EmployeeStatus.ACTIVE));
      contractRows.add(
          new ContractRow(
              companyId,
              empId,
              ContractType.FIXED_TERM,
              LocalDate.of(2026, 4, 15),
              today.plusDays(30),
              null));
      EmploymentContract contract = new EmploymentContract(groupId, companyId, empId);
      contract.apply(
          "HD-" + i,
          ContractType.FIXED_TERM,
          LocalDate.of(2026, 4, 15),
          today.plusDays(30),
          null,
          null);
      endingContracts.add(contract);
    }

    // 4. Contract ending at today+31 -> outside 30-day window (not included if filtered by query,
    //    and unitB employee excluded by unitFilter)
    UUID unitTwoEmp = UUID.randomUUID();
    people.add(
        new DashboardEmployeeRow(
            companyId,
            unitTwoEmp,
            unitTwo,
            null,
            "NV-B",
            "Nhân viên B",
            Gender.MALE,
            LocalDate.of(1991, 3, 10),
            LocalDate.of(2026, 1, 1),
            null,
            EmployeeStatus.ACTIVE));
    EmploymentContract unitTwoContract = new EmploymentContract(groupId, companyId, unitTwoEmp);
    unitTwoContract.apply(
        "HD-B", ContractType.FIXED_TERM, LocalDate.of(2026, 4, 15), today.plusDays(30), null, null);
    endingContracts.add(unitTwoContract);

    DashboardQuery query =
        new DashboardQuery(Set.of(companyId), Set.of(unitA), start, end, asOf, today, 30, 10);
    EmployeeDashboardStats stats =
        DashboardStatsCalculator.compute(
            query, people, List.of(), contractRows, endingContracts, null);

    // 13 opening (nullDob + 12 active), 1 joined (leaver on 01/03), 1 left (leaver on 31/03), 13
    // closing
    assertThat(stats.opening()).isEqualTo(13);
    assertThat(stats.joined()).isEqualTo(1);
    assertThat(stats.left()).isEqualTo(1);
    assertThat(stats.closing()).isEqualTo(13);
    assertThat(stats.otherGenderCount()).isEqualTo(1);
    assertThat(stats.expiringContractsTotal()).isEqualTo(12);
    assertThat(stats.expiringContracts()).hasSize(10);
    // 12 active + 1 leaver whose leavingOn is 31/03 (> asOf 15/03) = 13 March birthdays in unitA
    assertThat(stats.birthdaysTotal()).isEqualTo(13);
    assertThat(stats.birthdays()).hasSize(10);
    assertThat(stats.birthdays().get(0).day()).isEqualTo(1);
    assertThat(stats.monthlyTrend()).hasSize(6);
    assertThat(stats.monthlyTrend().get(5))
        .isEqualTo(new MonthlyTrendPoint("2027-03", 13, 1, 1, 13));
  }

  @Test
  void computesSixMonthTrendRespectingUnitTransfersAndCallerScope() {
    UUID companyId = UUID.randomUUID();
    UUID unitSales = UUID.randomUUID();
    UUID unitTech = UUID.randomUUID();

    // Emp 1: hired 2026-09-01 in unitSales, active throughout 6 months (2026-10..2027-03)
    UUID empStayer = UUID.randomUUID();
    // Emp 2: hired 2026-11-15 in unitSales, left 2027-02-20
    UUID empJoinLeave = UUID.randomUUID();
    // Emp 3: hired 2026-08-01 in unitTech, transferred to unitSales on 2027-01-01
    UUID empTransfer = UUID.randomUUID();
    // Emp 4: hired 2026-08-01 in unitTech (outside unitSales scope)
    UUID empOtherUnit = UUID.randomUUID();

    List<DashboardEmployeeRow> people =
        List.of(
            new DashboardEmployeeRow(
                companyId,
                empStayer,
                unitSales,
                null,
                "NV-1",
                "Stayer",
                Gender.MALE,
                LocalDate.of(1992, 1, 10),
                LocalDate.of(2026, 9, 1),
                null,
                EmployeeStatus.ACTIVE),
            new DashboardEmployeeRow(
                companyId,
                empJoinLeave,
                unitSales,
                null,
                "NV-2",
                "JoinLeave",
                Gender.FEMALE,
                LocalDate.of(1993, 5, 10),
                LocalDate.of(2026, 11, 15),
                LocalDate.of(2027, 2, 20),
                EmployeeStatus.TERMINATED),
            new DashboardEmployeeRow(
                companyId,
                empTransfer,
                unitSales,
                null,
                "NV-3",
                "Transfer",
                Gender.MALE,
                LocalDate.of(1994, 7, 10),
                LocalDate.of(2026, 8, 1),
                null,
                EmployeeStatus.ACTIVE),
            new DashboardEmployeeRow(
                companyId,
                empOtherUnit,
                unitTech,
                null,
                "NV-4",
                "OtherUnit",
                Gender.FEMALE,
                LocalDate.of(1995, 8, 10),
                LocalDate.of(2026, 8, 1),
                null,
                EmployeeStatus.ACTIVE));

    List<AssignmentRow> assignments =
        List.of(
            new AssignmentRow(
                companyId,
                empTransfer,
                unitTech,
                LocalDate.of(2026, 8, 1),
                LocalDate.of(2026, 12, 31)),
            new AssignmentRow(companyId, empTransfer, unitSales, LocalDate.of(2027, 1, 1), null));

    CallerAccess unitScopedCaller =
        new CallerAccess(
            UUID.randomUUID(),
            "mgr@example.com",
            false,
            Map.of(),
            Set.of(),
            new DataScope(
                false, Map.of(companyId, new CompanyReach(false, Set.of(unitSales), false))));

    DashboardQuery query =
        new DashboardQuery(
            Set.of(companyId),
            Set.of(),
            LocalDate.of(2027, 3, 1),
            LocalDate.of(2027, 3, 31),
            LocalDate.of(2027, 3, 15),
            LocalDate.of(2027, 3, 15),
            30,
            10);

    EmployeeDashboardStats stats =
        DashboardStatsCalculator.compute(
            query, people, assignments, List.of(), List.of(), unitScopedCaller);

    assertThat(stats.monthlyTrend())
        .containsExactly(
            new MonthlyTrendPoint("2026-10", 1, 0, 0, 1),
            new MonthlyTrendPoint("2026-11", 1, 1, 0, 2),
            new MonthlyTrendPoint("2026-12", 2, 0, 0, 2),
            new MonthlyTrendPoint("2027-01", 3, 0, 0, 3),
            new MonthlyTrendPoint("2027-02", 3, 0, 1, 2),
            new MonthlyTrendPoint("2027-03", 2, 0, 0, 2));
  }
}
