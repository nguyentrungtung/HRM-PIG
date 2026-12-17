package vn.hrmpig.employee.internal.service;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import vn.hrmpig.employee.EmployeeDashboardStats;
import vn.hrmpig.employee.EmployeeDashboardStats.BirthdayEntry;
import vn.hrmpig.employee.EmployeeDashboardStats.DashboardQuery;
import vn.hrmpig.employee.EmployeeDashboardStats.MonthlyTrendPoint;
import vn.hrmpig.employee.EmployeeDashboardStats.UnitCount;
import vn.hrmpig.employee.EmployeeStatus;
import vn.hrmpig.employee.ExpiringContractItem;
import vn.hrmpig.employee.Gender;
import vn.hrmpig.employee.internal.dto.HeadcountRows.AssignmentRow;
import vn.hrmpig.employee.internal.dto.HeadcountRows.ContractRow;
import vn.hrmpig.employee.internal.dto.HeadcountRows.DashboardEmployeeRow;
import vn.hrmpig.employee.internal.dto.HeadcountRows.EmployeeRow;
import vn.hrmpig.employee.internal.entity.EmploymentContract;
import vn.hrmpig.identity.CallerAccess;

/** Pure aggregation of monthly KPIs, breakdowns, birthdays and expiring contracts for US-48. */
@SuppressWarnings("PMD.ExcessiveImports")
final class DashboardStatsCalculator {

  static final int TREND_MONTHS = 6;

  private DashboardStatsCalculator() {}

  static List<MonthlyTrendPoint> emptyTrend(LocalDate periodStart) {
    YearMonth target = YearMonth.from(periodStart);
    List<MonthlyTrendPoint> points = new ArrayList<>(TREND_MONTHS);
    for (int offset = TREND_MONTHS - 1; offset >= 0; offset--) {
      points.add(new MonthlyTrendPoint(target.minusMonths(offset).toString(), 0, 0, 0, 0));
    }
    return List.copyOf(points);
  }

  static EmployeeDashboardStats compute(
      DashboardQuery query,
      List<DashboardEmployeeRow> empRows,
      List<AssignmentRow> assignRows,
      List<ContractRow> contractRows,
      List<EmploymentContract> endingContracts,
      CallerAccess caller) {
    Map<UUID, List<AssignmentRow>> primariesByEmp = groupAssignmentsByEmp(assignRows);
    Map<UUID, List<AssignmentRow>> primariesByComp = groupAssignmentsByCompany(assignRows);
    Map<UUID, List<ContractRow>> contractsByComp = groupContractsByCompany(contractRows);
    Map<UUID, List<DashboardEmployeeRow>> empByComp = groupEmployeesByCompany(empRows);
    Map<UUID, DashboardEmployeeRow> empById = indexEmployeesById(empRows);

    Accumulator acc = new Accumulator(query, primariesByEmp, caller);
    for (UUID cid : query.companyIds()) {
      acc.acceptCompany(
          cid,
          empByComp.getOrDefault(cid, List.of()),
          primariesByComp.getOrDefault(cid, List.of()),
          contractsByComp.getOrDefault(cid, List.of()));
    }
    acc.acceptContracts(endingContracts, empById);
    List<MonthlyTrendPoint> trend = computeMonthlyTrend(query, empByComp, primariesByEmp, caller);
    return acc.toStats(trend);
  }

  private static List<MonthlyTrendPoint> computeMonthlyTrend(
      DashboardQuery query,
      Map<UUID, List<DashboardEmployeeRow>> empByComp,
      Map<UUID, List<AssignmentRow>> primariesByEmp,
      CallerAccess caller) {
    YearMonth target = YearMonth.from(query.start());
    List<MonthlyTrendPoint> points = new ArrayList<>(TREND_MONTHS);
    for (int offset = TREND_MONTHS - 1; offset >= 0; offset--) {
      YearMonth ym = target.minusMonths(offset);
      points.add(computeTrendMonth(ym, query, empByComp, primariesByEmp, caller));
    }
    return List.copyOf(points);
  }

  private static MonthlyTrendPoint computeTrendMonth(
      YearMonth ym,
      DashboardQuery query,
      Map<UUID, List<DashboardEmployeeRow>> empByComp,
      Map<UUID, List<AssignmentRow>> primariesByEmp,
      CallerAccess caller) {
    LocalDate monthStart = ym.atDay(1);
    LocalDate monthEnd = ym.atEndOfMonth();
    TrendCounter counter = new TrendCounter();
    for (UUID cid : query.companyIds()) {
      for (DashboardEmployeeRow row : empByComp.getOrDefault(cid, List.of())) {
        UUID unitAtEnd =
            resolveUnit(row, primariesByEmp.getOrDefault(row.id(), List.of()), monthEnd);
        if (matchesScopeAndUnit(row, unitAtEnd, query.unitFilter(), caller)) {
          counter.accept(row, monthStart, monthEnd);
        }
      }
    }
    return counter.toPoint(ym.toString());
  }

  private static final class TrendCounter {
    private long opening;
    private long joined;
    private long left;
    private long closing;

    void accept(DashboardEmployeeRow row, LocalDate monthStart, LocalDate monthEnd) {
      if (wasEmployedBefore(row.hireDate(), row.leavingOn(), monthStart)) {
        opening++;
      }
      if (inRange(row.hireDate(), monthStart, monthEnd)) {
        joined++;
      }
      if (row.leavingOn() != null && inRange(row.leavingOn(), monthStart, monthEnd)) {
        left++;
      }
      if (isEmployedAt(row.hireDate(), row.leavingOn(), monthEnd)) {
        closing++;
      }
    }

    MonthlyTrendPoint toPoint(String month) {
      return new MonthlyTrendPoint(month, opening, joined, left, closing);
    }
  }

  private static boolean wasEmployedBefore(
      LocalDate hireDate, LocalDate leavingOn, LocalDate start) {
    return hireDate.isBefore(start) && (leavingOn == null || !leavingOn.isBefore(start));
  }

  private static boolean inRange(LocalDate date, LocalDate start, LocalDate end) {
    return !date.isBefore(start) && !date.isAfter(end);
  }

  private static boolean isEmployedAt(LocalDate hireDate, LocalDate leavingOn, LocalDate date) {
    return !hireDate.isAfter(date) && (leavingOn == null || leavingOn.isAfter(date));
  }

  private static boolean matchesScopeAndUnit(
      DashboardEmployeeRow row, UUID resolvedUnitId, Set<UUID> unitFilter, CallerAccess caller) {
    if (unitFilter != null && !unitFilter.isEmpty() && !unitFilter.contains(resolvedUnitId)) {
      return false;
    }
    return caller == null || caller.reaches(row.companyId(), resolvedUnitId, row.accountId());
  }

  private static UUID resolveUnit(
      DashboardEmployeeRow row, List<AssignmentRow> primaries, LocalDate onDate) {
    EmployeeRow minimal =
        new EmployeeRow(
            row.companyId(),
            row.id(),
            row.unitId(),
            row.accountId(),
            row.hireDate(),
            row.leavingOn());
    return HeadcountCalculator.resolveUnitAt(minimal, primaries, onDate);
  }

  private static EmployeeRow toEmployeeRow(DashboardEmployeeRow row) {
    return new EmployeeRow(
        row.companyId(), row.id(), row.unitId(), row.accountId(), row.hireDate(), row.leavingOn());
  }

  private static Map<UUID, List<AssignmentRow>> groupAssignmentsByEmp(List<AssignmentRow> rows) {
    Map<UUID, List<AssignmentRow>> map = new HashMap<>();
    for (AssignmentRow row : rows) {
      map.computeIfAbsent(row.employeeId(), k -> new ArrayList<>()).add(row);
    }
    return map;
  }

  private static Map<UUID, List<AssignmentRow>> groupAssignmentsByCompany(
      List<AssignmentRow> rows) {
    Map<UUID, List<AssignmentRow>> map = new HashMap<>();
    for (AssignmentRow row : rows) {
      map.computeIfAbsent(row.companyId(), k -> new ArrayList<>()).add(row);
    }
    return map;
  }

  private static Map<UUID, List<ContractRow>> groupContractsByCompany(List<ContractRow> rows) {
    Map<UUID, List<ContractRow>> map = new HashMap<>();
    for (ContractRow row : rows) {
      map.computeIfAbsent(row.companyId(), k -> new ArrayList<>()).add(row);
    }
    return map;
  }

  private static Map<UUID, List<DashboardEmployeeRow>> groupEmployeesByCompany(
      List<DashboardEmployeeRow> rows) {
    Map<UUID, List<DashboardEmployeeRow>> map = new HashMap<>();
    for (DashboardEmployeeRow row : rows) {
      map.computeIfAbsent(row.companyId(), k -> new ArrayList<>()).add(row);
    }
    return map;
  }

  private static Map<UUID, DashboardEmployeeRow> indexEmployeesById(
      List<DashboardEmployeeRow> rows) {
    Map<UUID, DashboardEmployeeRow> map = new HashMap<>(rows.size());
    for (DashboardEmployeeRow row : rows) {
      map.put(row.id(), row);
    }
    return map;
  }

  private static final class Accumulator {
    private final DashboardQuery query;
    private final Map<UUID, List<AssignmentRow>> primariesByEmp;
    private final CallerAccess caller;
    private final int limit;

    private long opening;
    private long joined;
    private long left;
    private long closing;
    private long probation;
    private long fixedTerm;
    private long indefinite;
    private long noContract;
    private long male;
    private long female;
    private long otherGender;
    private final Map<UUID, Long> unitCounts = new LinkedHashMap<>();
    private final List<BirthdayEntry> birthdays = new ArrayList<>();
    private long expiringTotal;
    private final List<ExpiringContractItem> expiringItems = new ArrayList<>();

    Accumulator(
        DashboardQuery query, Map<UUID, List<AssignmentRow>> primariesByEmp, CallerAccess caller) {
      this.query = query;
      this.primariesByEmp = primariesByEmp;
      this.caller = caller;
      this.limit = Math.max(1, query.limit());
    }

    void acceptCompany(
        UUID companyId,
        List<DashboardEmployeeRow> people,
        List<AssignmentRow> companyAssignments,
        List<ContractRow> companyContracts) {
      List<EmployeeRow> scopedAtEnd = new ArrayList<>();
      for (DashboardEmployeeRow row : people) {
        List<AssignmentRow> empPrimaries = primariesByEmp.getOrDefault(row.id(), List.of());
        UUID unitAtEnd = resolveUnit(row, empPrimaries, query.end());
        if (matchesScopeAndUnit(row, unitAtEnd, query.unitFilter(), caller)) {
          scopedAtEnd.add(toEmployeeRow(row));
          if (isEmployedAt(row.hireDate(), row.leavingOn(), query.end())) {
            unitCounts.merge(unitAtEnd, 1L, Long::sum);
            countGender(row.gender());
          }
        }
        collectBirthdayIfEligible(row, empPrimaries);
      }

      if (!scopedAtEnd.isEmpty()) {
        HeadcountCalculator.CompanyResult r =
            HeadcountCalculator.computeCompany(
                scopedAtEnd,
                companyAssignments,
                companyContracts,
                query.start(),
                query.end(),
                query.asOf());
        opening += r.opening();
        joined += r.joined();
        left += r.left();
        closing += r.closing();
        probation += r.probationContracts();
        fixedTerm += r.fixedTermContracts();
        indefinite += r.indefiniteContracts();
        noContract += r.noContractCount();
      }
      if (companyId == null) {
        throw new IllegalStateException("companyId must not be null");
      }
    }

    void acceptContracts(
        List<EmploymentContract> endingContracts, Map<UUID, DashboardEmployeeRow> empById) {
      LocalDate today = query.today();
      for (EmploymentContract c : endingContracts) {
        DashboardEmployeeRow emp = empById.get(c.getEmployeeId());
        if (emp == null || emp.status() != EmployeeStatus.ACTIVE) {
          continue;
        }
        if (!isEmployedAt(emp.hireDate(), emp.leavingOn(), today)) {
          continue;
        }
        UUID unitAtToday =
            resolveUnit(emp, primariesByEmp.getOrDefault(emp.id(), List.of()), today);
        if (!matchesScopeAndUnit(emp, unitAtToday, query.unitFilter(), caller)) {
          continue;
        }
        expiringTotal++;
        if (expiringItems.size() < limit) {
          expiringItems.add(
              new ExpiringContractItem(
                  c.getId(),
                  emp.id(),
                  emp.code(),
                  emp.fullName(),
                  unitAtToday,
                  emp.accountId(),
                  c.getNumber(),
                  c.getEndDate()));
        }
      }
    }

    private void collectBirthdayIfEligible(
        DashboardEmployeeRow row, List<AssignmentRow> empPrimaries) {
      LocalDate dob = row.dateOfBirth();
      if (dob == null || dob.getMonthValue() != query.start().getMonthValue()) {
        return;
      }
      if (!isEmployedAt(row.hireDate(), row.leavingOn(), query.asOf())) {
        return;
      }
      UUID unitAtAsOf = resolveUnit(row, empPrimaries, query.asOf());
      if (!matchesScopeAndUnit(row, unitAtAsOf, query.unitFilter(), caller)) {
        return;
      }
      birthdays.add(
          new BirthdayEntry(
              row.id(),
              row.code(),
              row.fullName(),
              unitAtAsOf,
              dob.getMonthValue(),
              dob.getDayOfMonth()));
    }

    private void countGender(Gender gender) {
      if (gender == Gender.MALE) {
        male++;
      } else if (gender == Gender.FEMALE) {
        female++;
      } else {
        otherGender++;
      }
    }

    EmployeeDashboardStats toStats(List<MonthlyTrendPoint> monthlyTrend) {
      List<UnitCount> units =
          unitCounts.entrySet().stream()
              .map(e -> new UnitCount(e.getKey(), e.getValue()))
              .sorted(Comparator.comparingLong(UnitCount::count).reversed())
              .toList();
      List<BirthdayEntry> sortedBirthdays =
          birthdays.stream()
              .sorted(
                  Comparator.comparingInt(BirthdayEntry::day)
                      .thenComparing(BirthdayEntry::employeeCode))
              .limit(limit)
              .toList();
      return new EmployeeDashboardStats(
          opening,
          joined,
          left,
          closing,
          probation,
          fixedTerm,
          indefinite,
          noContract,
          male,
          female,
          otherGender,
          units,
          expiringTotal,
          List.copyOf(expiringItems),
          birthdays.size(),
          sortedBirthdays,
          monthlyTrend);
    }
  }
}
