package vn.hrmpig.employee;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Read-only aggregated employee statistics and operational lists for the HR dashboard (US-48). */
public record EmployeeDashboardStats(
    long opening,
    long joined,
    long left,
    long closing,
    long probationContracts,
    long fixedTermContracts,
    long indefiniteContracts,
    long noContractCount,
    long maleCount,
    long femaleCount,
    long otherGenderCount,
    List<UnitCount> unitCounts,
    long expiringContractsTotal,
    List<ExpiringContractItem> expiringContracts,
    long birthdaysTotal,
    List<BirthdayEntry> birthdays,
    List<MonthlyTrendPoint> monthlyTrend) {

  /** Query parameters for {@link EmployeeFacade#hrDashboardStats(DashboardQuery)}. */
  public record DashboardQuery(
      Set<UUID> companyIds,
      Set<UUID> unitFilter,
      LocalDate start,
      LocalDate end,
      LocalDate asOf,
      LocalDate today,
      int expiringWithinDays,
      int limit) {}

  /** Active headcount in one unit at the reporting period end. */
  public record UnitCount(UUID unitId, long count) {}

  /** Birthday item enriched with employee code and resolved unit id for dashboard rendering. */
  public record BirthdayEntry(
      UUID employeeId, String employeeCode, String fullName, UUID unitId, int month, int day) {}

  /** Headcount summary for one month in the rolling 6-month dashboard trend. */
  public record MonthlyTrendPoint(
      String month, long opening, long joined, long left, long closing) {}
}
