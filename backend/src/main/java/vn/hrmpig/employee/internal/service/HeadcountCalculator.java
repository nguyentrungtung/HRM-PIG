package vn.hrmpig.employee.internal.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import vn.hrmpig.employee.ContractType;
import vn.hrmpig.employee.internal.dto.HeadcountRows.AssignmentRow;
import vn.hrmpig.employee.internal.dto.HeadcountRows.ContractRow;
import vn.hrmpig.employee.internal.dto.HeadcountRows.EmployeeRow;
import vn.hrmpig.employee.internal.service.contract.ContractRules;

/**
 * Pure monthly headcount, contract-structure and unit-assignment calculations (US-23, TASK-025).
 */
final class HeadcountCalculator {

  private static final int RATE_SCALE = 2;

  private HeadcountCalculator() {}

  /** Reporting window and contract reference date. */
  record Period(LocalDate start, LocalDate end, LocalDate asOf) {}

  /**
   * Computes company-level headcount and contract breakdown for {@code [start, end]} at {@code
   * asOf}.
   */
  static CompanyResult computeCompany(
      Collection<EmployeeRow> people,
      Collection<AssignmentRow> primaries,
      Collection<ContractRow> contracts,
      LocalDate start,
      LocalDate end,
      LocalDate asOf) {
    return computeCompany(people, primaries, contracts, new Period(start, end, asOf));
  }

  /** Computes company-level headcount and contract breakdown for {@code period}. */
  static CompanyResult computeCompany(
      Collection<EmployeeRow> people,
      Collection<AssignmentRow> primaries,
      Collection<ContractRow> contracts,
      Period period) {
    Map<UUID, List<ContractRow>> contractsByEmp = groupContracts(contracts);
    if (primaries == null) {
      throw new IllegalArgumentException("primaries must not be null");
    }
    Accumulator acc = new Accumulator();
    for (EmployeeRow e : people) {
      acc.accept(e, contractsByEmp.getOrDefault(e.id(), List.of()), period);
    }
    return acc.toResult();
  }

  /** Computes per-unit breakdown assigning each employee to their primary unit at {@code end}. */
  static Map<UUID, CompanyResult> computeUnits(
      Collection<UUID> unitIds,
      Collection<EmployeeRow> people,
      Collection<AssignmentRow> primaries,
      Collection<ContractRow> contracts,
      Period period) {
    Map<UUID, List<AssignmentRow>> primariesByEmp = groupAssignments(primaries);
    Map<UUID, List<ContractRow>> contractsByEmp = groupContracts(contracts);
    Map<UUID, Accumulator> accByUnit = new LinkedHashMap<>();
    for (UUID unitId : unitIds) {
      accByUnit.put(unitId, new Accumulator());
    }
    for (EmployeeRow e : people) {
      UUID unitId = resolveUnitAt(e, primariesByEmp.getOrDefault(e.id(), List.of()), period.end());
      Accumulator acc = accByUnit.get(unitId);
      if (acc != null) {
        acc.accept(e, contractsByEmp.getOrDefault(e.id(), List.of()), period);
      }
    }
    Map<UUID, CompanyResult> result = new LinkedHashMap<>();
    accByUnit.forEach((unitId, acc) -> result.put(unitId, acc.toResult()));
    return result;
  }

  /** Resolves an employee's primary unit at period end (falling back to current unit). */
  static UUID resolveUnitAt(EmployeeRow employee, List<AssignmentRow> primaries, LocalDate end) {
    LocalDate effectiveDay =
        employee.leavingOn() != null && employee.leavingOn().isBefore(end)
            ? employee.leavingOn()
            : end;
    return primaries.stream()
        .filter(a -> !a.startDate().isAfter(effectiveDay))
        .filter(a -> a.endDate() == null || !a.endDate().isBefore(effectiveDay))
        .max(Comparator.comparing(AssignmentRow::startDate))
        .map(AssignmentRow::unitId)
        .orElse(employee.unitId());
  }

  /** Calculates {@code left / ((opening + closing) / 2) * 100} rounded to 2 decimals. */
  static double turnoverRatePct(long opening, long left, long closing) {
    long sum = opening + closing;
    if (sum <= 0 || left <= 0) {
      return 0.0;
    }
    return BigDecimal.valueOf(left * 200L)
        .divide(BigDecimal.valueOf(sum), RATE_SCALE, RoundingMode.HALF_UP)
        .doubleValue();
  }

  private static Map<UUID, List<AssignmentRow>> groupAssignments(
      Collection<AssignmentRow> primaries) {
    Map<UUID, List<AssignmentRow>> byEmp = new HashMap<>();
    for (AssignmentRow row : primaries) {
      byEmp.computeIfAbsent(row.employeeId(), k -> new java.util.ArrayList<>()).add(row);
    }
    return byEmp;
  }

  private static Map<UUID, List<ContractRow>> groupContracts(Collection<ContractRow> contracts) {
    Map<UUID, List<ContractRow>> byEmp = new HashMap<>();
    for (ContractRow row : contracts) {
      byEmp.computeIfAbsent(row.employeeId(), k -> new java.util.ArrayList<>()).add(row);
    }
    return byEmp;
  }

  private static Optional<ContractRow> activeContractOn(
      List<ContractRow> empContracts, LocalDate asOf) {
    return empContracts.stream()
        .filter(c -> !c.startDate().isAfter(asOf))
        .filter(c -> isNotEndedOn(c, asOf))
        .max(Comparator.comparing(ContractRow::startDate));
  }

  private static boolean isNotEndedOn(ContractRow c, LocalDate asOf) {
    LocalDate lastDay = ContractRules.lastDay(c.endDate(), c.terminatedOn());
    return lastDay == null || !asOf.isAfter(lastDay);
  }

  private static boolean isExpiringOn(ContractRow c, LocalDate asOf) {
    if (c.terminatedOn() != null || c.endDate() == null || c.startDate().isAfter(asOf)) {
      return false;
    }
    long daysLeft = ChronoUnit.DAYS.between(asOf, c.endDate());
    return daysLeft >= 0 && daysLeft <= ContractRules.NOTICE_DAYS;
  }

  private static final class Accumulator {
    private long opening;
    private long joined;
    private long left;
    private long closing;
    private long expiring;
    private final Map<ContractType, Long> byType = new EnumMap<>(ContractType.class);
    private long noContract;

    void accept(EmployeeRow e, List<ContractRow> empContracts, Period period) {
      if (wasEmployedAtStart(e, period.start())) {
        opening++;
      }
      if (joinedInPeriod(e, period.start(), period.end())) {
        joined++;
      }
      if (leftInPeriod(e, period.start(), period.end())) {
        left++;
      }
      if (remainsEmployedAtEnd(e, period.end())) {
        closing++;
        countClosingContracts(empContracts, period.asOf());
      }
    }

    private static boolean wasEmployedAtStart(EmployeeRow e, LocalDate start) {
      LocalDate leave = e.leavingOn();
      return e.hireDate().isBefore(start) && (leave == null || !leave.isBefore(start));
    }

    private static boolean joinedInPeriod(EmployeeRow e, LocalDate start, LocalDate end) {
      return !e.hireDate().isBefore(start) && !e.hireDate().isAfter(end);
    }

    private static boolean leftInPeriod(EmployeeRow e, LocalDate start, LocalDate end) {
      LocalDate leave = e.leavingOn();
      return leave != null && !leave.isBefore(start) && !leave.isAfter(end);
    }

    private static boolean remainsEmployedAtEnd(EmployeeRow e, LocalDate end) {
      LocalDate leave = e.leavingOn();
      return !e.hireDate().isAfter(end) && (leave == null || leave.isAfter(end));
    }

    private void countClosingContracts(List<ContractRow> empContracts, LocalDate asOf) {
      Optional<ContractRow> active = activeContractOn(empContracts, asOf);
      if (active.isPresent()) {
        byType.merge(active.get().type(), 1L, Long::sum);
      } else {
        noContract++;
      }
      if (empContracts.stream().anyMatch(c -> isExpiringOn(c, asOf))) {
        expiring++;
      }
    }

    CompanyResult toResult() {
      return new CompanyResult(
          opening,
          joined,
          left,
          closing,
          expiring,
          byType.getOrDefault(ContractType.PROBATION, 0L),
          byType.getOrDefault(ContractType.FIXED_TERM, 0L),
          byType.getOrDefault(ContractType.INDEFINITE, 0L),
          noContract);
    }
  }

  /** Aggregated headcount and contract counts. */
  record CompanyResult(
      long opening,
      long joined,
      long left,
      long closing,
      long expiringContracts,
      long probationContracts,
      long fixedTermContracts,
      long indefiniteContracts,
      long noContractCount) {}
}
