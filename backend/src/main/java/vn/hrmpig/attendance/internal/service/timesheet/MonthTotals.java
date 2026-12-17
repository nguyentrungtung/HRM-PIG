package vn.hrmpig.attendance.internal.service.timesheet;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The month of one employee summed from its days (TASK-036 §3 C, AC11, AC12, AC40).
 *
 * @param standardUnits units the shifts expected in the employment (AC20)
 * @param workUnits units worked
 * @param absenceUnits units on approved requests, by kind
 * @param absentUnits units absent without a request
 * @param paidUnits work + holidays + paid absences: annual, paid statutory, business trip (AC40)
 * @param holidayUnits units of public and compensatory holidays (AC31)
 * @param unpaidUnits units of unpaid leave
 * @param insuranceUnits units paid by social insurance (sick, maternity…)
 * @param missingDays days with a missing arrival or departure
 * @param lateCounts late arrivals per bucket of {@link TimesheetRule#lateBuckets()}
 * @param lateMinutes total minutes late
 * @param earlyCount days left early
 * @param earlyMinutes total minutes left early
 * @param lateStayMinutes total minutes stayed after the shift
 * @param noSocialInsurance 14 or more units of unpaid leave: no social insurance that month and no
 *     annual leave accrues (AC33)
 */
public record MonthTotals(
    BigDecimal standardUnits,
    BigDecimal workUnits,
    Map<AbsenceKind, BigDecimal> absenceUnits,
    BigDecimal absentUnits,
    BigDecimal paidUnits,
    BigDecimal holidayUnits,
    BigDecimal unpaidUnits,
    BigDecimal insuranceUnits,
    int missingDays,
    List<Integer> lateCounts,
    int lateMinutes,
    int earlyCount,
    int earlyMinutes,
    int lateStayMinutes,
    boolean noSocialInsurance) {

  /** Unpaid leave units from which the month has no social insurance (AC33). */
  public static final BigDecimal NO_INSURANCE_FROM = BigDecimal.valueOf(14);

  /** Copies the collections. */
  public MonthTotals {
    absenceUnits = Map.copyOf(absenceUnits);
    lateCounts = List.copyOf(lateCounts);
  }

  /** Sums {@code days} under {@code rule}. */
  public static MonthTotals of(List<DayResult> days, TimesheetRule rule) {
    BigDecimal standard = BigDecimal.ZERO;
    BigDecimal work = BigDecimal.ZERO;
    BigDecimal absent = BigDecimal.ZERO;
    BigDecimal holiday = BigDecimal.ZERO;
    Map<AbsenceKind, BigDecimal> absence = new EnumMap<>(AbsenceKind.class);
    int[] counts = new int[rule.lateBuckets().size() + 1];
    int missing = 0;
    int late = 0;
    int earlyDays = 0;
    int early = 0;
    int stay = 0;
    for (DayResult day : days) {
      standard = standard.add(day.standardUnits());
      work = work.add(day.workUnits());
      absent = absent.add(day.absentUnits());
      holiday = holiday.add(day.holidayUnits());
      day.absenceUnits().forEach((kind, units) -> absence.merge(kind, units, BigDecimal::add));
      missing += day.missingData() ? 1 : 0;
      if (day.lateBucket() >= 0 && day.lateBucket() < counts.length) {
        counts[day.lateBucket()]++;
      }
      late += day.lateMinutes();
      earlyDays += day.earlyMinutes() > 0 ? 1 : 0;
      early += day.earlyMinutes();
      stay += day.lateStayMinutes();
    }
    return new MonthTotals(
        rule.standardDays().fixed() != null ? rule.standardDays().fixed() : standard,
        work,
        absence,
        absent,
        paid(work.add(holiday), absence),
        holiday,
        byPay(absence, AbsenceKind.Pay.UNPAID),
        byPay(absence, AbsenceKind.Pay.INSURANCE),
        missing,
        Arrays.stream(counts).boxed().toList(),
        late,
        earlyDays,
        early,
        stay,
        byPay(absence, AbsenceKind.Pay.UNPAID).compareTo(NO_INSURANCE_FROM) >= 0);
  }

  private static BigDecimal byPay(Map<AbsenceKind, BigDecimal> absence, AbsenceKind.Pay pay) {
    return absence.entrySet().stream()
        .filter(e -> e.getKey().pay() == pay)
        .map(Map.Entry::getValue)
        .reduce(BigDecimal.ZERO, BigDecimal::add);
  }

  private static BigDecimal paid(BigDecimal work, Map<AbsenceKind, BigDecimal> absence) {
    return absence.entrySet().stream()
        .filter(e -> e.getKey().pay() == AbsenceKind.Pay.PAID)
        .map(Map.Entry::getValue)
        .reduce(work, BigDecimal::add);
  }
}
