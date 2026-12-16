package vn.hrmpig.leave.internal.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.Month;
import java.time.Period;
import java.time.YearMonth;
import java.util.Set;

/**
 * Pure annual-leave calculator (US-18, BR-13, SOLUTION §7b): seniority bonus, 0.5-day monthly
 * accrual, carry-over expiry after the configured month/day, and carry-over-first deduction.
 */
public final class LeaveCalculator {

  private static final BigDecimal TWO = BigDecimal.valueOf(2);
  private static final BigDecimal TWELVE = BigDecimal.valueOf(12);

  private LeaveCalculator() {}

  /**
   * Policy parameters of a company.
   *
   * @param baseDays base annual days (default 12.0)
   * @param seniorityBonusDays bonus days per milestone (default 1.0)
   * @param seniorityStepYears full years per milestone (default 5)
   * @param accrueMonthly monthly accrual flag (default true)
   * @param carryOverExpiryMonth month (1..12, default 3)
   * @param carryOverExpiryDay day (1..31, default 31)
   */
  public record PolicySpec(
      BigDecimal baseDays,
      BigDecimal seniorityBonusDays,
      int seniorityStepYears,
      boolean accrueMonthly,
      int carryOverExpiryMonth,
      int carryOverExpiryDay) {

    /** Statutory default policy (Labour Code 2019: 12 days, +1/5y, monthly, 31/03). */
    public static final PolicySpec DEFAULT =
        new PolicySpec(new BigDecimal("12.0"), new BigDecimal("1.0"), 5, true, 3, 31);
  }

  /**
   * What stops annual leave from accruing in some months of the year.
   *
   * @param leavingOn last working day: no accrual after its month (Q10), or null
   * @param pausedMonths months (1..12) without accrual: 14 or more days of unpaid leave (AC33)
   */
  public record Accrual(LocalDate leavingOn, Set<Integer> pausedMonths) {

    /** Nothing stops the accrual. */
    public static final Accrual NONE = new Accrual(null, Set.of());

    /** Copies the months. */
    public Accrual {
      pausedMonths = pausedMonths == null ? Set.of() : Set.copyOf(pausedMonths);
    }
  }

  /**
   * Stored ledger counters of an employee in a year.
   *
   * @param carriedOver total days carried from previous year
   * @param carriedOverUsed carry-over days already consumed while unexpired
   * @param adjusted net manual adjustments
   * @param used days consumed from current year's entitlement
   */
  public record StoredLedger(
      BigDecimal carriedOver, BigDecimal carriedOverUsed, BigDecimal adjusted, BigDecimal used) {

    /** Empty ledger when no row exists yet. */
    public static final StoredLedger ZERO =
        new StoredLedger(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
  }

  /**
   * Computed balance snapshot for a year as of {@code today}.
   *
   * @param annualQuota full-year quota including seniority bonus
   * @param entitled accrued entitlement so far
   * @param carriedOver active carry-over (0 after expiry date)
   * @param adjusted net manual adjustments
   * @param used total days taken in the year
   * @param remaining days still available
   */
  public record BalanceSnapshot(
      BigDecimal annualQuota,
      BigDecimal entitled,
      BigDecimal carriedOver,
      BigDecimal adjusted,
      BigDecimal used,
      BigDecimal remaining) {}

  /**
   * Split of a leave deduction between unexpired carry-over and current-year entitlement.
   *
   * @param fromCarryOver days deducted from unexpired carry-over
   * @param fromCurrentYear days deducted from current-year entitlement
   */
  public record DeductionSplit(BigDecimal fromCarryOver, BigDecimal fromCurrentYear) {}

  /** Validates that {@code value} is an exact multiple of 0.5 days. */
  public static boolean isHalfDayMultiple(BigDecimal value) {
    if (value == null) {
      return false;
    }
    return value.multiply(TWO).stripTrailingZeros().scale() <= 0;
  }

  /** Validates that {@code month} and {@code day} form a valid calendar day (allowing Feb 29). */
  public static boolean isValidMonthDay(int month, int day) {
    if (month < 1 || month > 12 || day < 1) {
      return false;
    }
    return day <= Month.of(month).maxLength();
  }

  /** Computes the leave balance of an employee in {@code year} as of {@code today}. */
  public static BalanceSnapshot compute(
      PolicySpec policy, LocalDate hireDate, int year, LocalDate today, StoredLedger ledger) {
    return compute(policy, hireDate, year, today, ledger, Accrual.NONE);
  }

  /**
   * Computes the leave balance; months after the leaving month and paused months do not accrue
   * (TASK-036 Q10, AC33).
   */
  public static BalanceSnapshot compute(
      PolicySpec policy,
      LocalDate hireDate,
      int year,
      LocalDate today,
      StoredLedger ledger,
      Accrual accrual) {
    BigDecimal annualQuota = computeAnnualQuota(policy, hireDate, year, today);
    BigDecimal entitled = computeEntitled(policy, hireDate, year, today, annualQuota, accrual);
    boolean expired = isCarryOverExpired(policy, year, today);
    BigDecimal availableCarry =
        expired
            ? BigDecimal.ZERO
            : ledger.carriedOver().subtract(ledger.carriedOverUsed()).max(BigDecimal.ZERO);
    BigDecimal activeCarry = expired ? BigDecimal.ZERO : scaleOne(ledger.carriedOver());
    BigDecimal adjusted = scaleOne(ledger.adjusted());
    BigDecimal totalUsed = scaleOne(ledger.carriedOverUsed().add(ledger.used()));
    BigDecimal remaining =
        scaleOne(entitled.add(availableCarry).add(ledger.adjusted()).subtract(ledger.used()));
    return new BalanceSnapshot(annualQuota, entitled, activeCarry, adjusted, totalUsed, remaining);
  }

  /**
   * Splits a deduction of {@code days} as of {@code today}: consumes unexpired carry-over first
   * (TASK-032 Q2), then current-year entitlement.
   */
  public static DeductionSplit splitDeduction(
      PolicySpec policy, int year, LocalDate today, StoredLedger ledger, BigDecimal days) {
    if (isCarryOverExpired(policy, year, today)) {
      return new DeductionSplit(scaleOne(BigDecimal.ZERO), scaleOne(days));
    }
    BigDecimal availableCarry =
        ledger.carriedOver().subtract(ledger.carriedOverUsed()).max(BigDecimal.ZERO);
    BigDecimal fromCarry = days.min(availableCarry);
    BigDecimal fromCurrent = days.subtract(fromCarry);
    return new DeductionSplit(scaleOne(fromCarry), scaleOne(fromCurrent));
  }

  private static BigDecimal computeAnnualQuota(
      PolicySpec policy, LocalDate hireDate, int year, LocalDate today) {
    if (hireDate.getYear() > year) {
      return scaleOne(BigDecimal.ZERO);
    }
    LocalDate asOf = referenceDate(year, today);
    int seniorityYears = hireDate.isAfter(asOf) ? 0 : Period.between(hireDate, asOf).getYears();
    int steps = seniorityYears / policy.seniorityStepYears();
    return scaleOne(
        policy.baseDays().add(policy.seniorityBonusDays().multiply(BigDecimal.valueOf(steps))));
  }

  private static BigDecimal computeEntitled(
      PolicySpec policy,
      LocalDate hireDate,
      int year,
      LocalDate today,
      BigDecimal annualQuota,
      Accrual accrual) {
    if (hireDate.getYear() > year) {
      return scaleOne(BigDecimal.ZERO);
    }
    int startMonth = eligibleStartMonth(hireDate, year);
    int endMonth = Math.min(accruedEndMonth(policy, year, today), lastMonth(accrual, year));
    int months = 0;
    for (int m = startMonth; m <= endMonth; m++) {
      if (!accrual.pausedMonths().contains(m)) {
        months++;
      }
    }
    if (months >= 12) {
      return annualQuota;
    }
    if (months == 0) {
      return scaleOne(BigDecimal.ZERO);
    }
    BigDecimal raw =
        annualQuota.multiply(BigDecimal.valueOf(months)).divide(TWELVE, 6, RoundingMode.HALF_UP);
    return roundHalfDay(raw);
  }

  /** The last month of {@code year} that accrues: up to the leaving month (Q10). */
  private static int lastMonth(Accrual accrual, int year) {
    LocalDate leaving = accrual.leavingOn();
    if (leaving == null || leaving.getYear() > year) {
      return 12;
    }
    return leaving.getYear() < year ? 0 : leaving.getMonthValue();
  }

  private static int eligibleStartMonth(LocalDate hireDate, int year) {
    if (hireDate.getYear() < year) {
      return 1;
    }
    return hireDate.getDayOfMonth() <= 15 ? hireDate.getMonthValue() : hireDate.getMonthValue() + 1;
  }

  private static int accruedEndMonth(PolicySpec policy, int year, LocalDate today) {
    if (!policy.accrueMonthly() || year < today.getYear()) {
      return 12;
    }
    if (year > today.getYear()) {
      return 0;
    }
    return today.getMonthValue();
  }

  private static LocalDate referenceDate(int year, LocalDate today) {
    if (year < today.getYear()) {
      return LocalDate.of(year, 12, 31);
    }
    if (year > today.getYear()) {
      return LocalDate.of(year, 1, 1);
    }
    return today;
  }

  private static boolean isCarryOverExpired(PolicySpec policy, int year, LocalDate today) {
    YearMonth ym = YearMonth.of(year, policy.carryOverExpiryMonth());
    int day = Math.min(policy.carryOverExpiryDay(), ym.lengthOfMonth());
    LocalDate expiry = ym.atDay(day);
    return today.isAfter(expiry);
  }

  private static BigDecimal roundHalfDay(BigDecimal value) {
    BigDecimal doubled = value.multiply(TWO).setScale(0, RoundingMode.HALF_UP);
    return doubled.divide(TWO, 1, RoundingMode.UNNECESSARY);
  }

  private static BigDecimal scaleOne(BigDecimal value) {
    return value.setScale(1, RoundingMode.HALF_UP);
  }
}
