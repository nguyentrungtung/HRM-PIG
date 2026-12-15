package vn.hrmpig.attendance.internal.service.timesheet;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import vn.hrmpig.attendance.ShiftSession;
import vn.hrmpig.attendance.internal.service.timesheet.MonthInputs.EmployeeMonth;
import vn.hrmpig.attendance.internal.service.timesheet.TimesheetDayStore.DayRow;
import vn.hrmpig.attendance.internal.service.timesheet.TimesheetDayStore.Manual;
import vn.hrmpig.attendance.internal.service.timesheet.TimesheetDayStore.StoredDay;

/**
 * Evaluates every day of an employee's month, honouring what HR set on the draft: days set by hand
 * (AC17) and days ticked "Áp dụng phép" (AC18). Overtime is the smaller of the approved hours and
 * the time actually stayed (AC37).
 */
final class MonthCalculator {

  private static final BigDecimal MINUTES_PER_HOUR = BigDecimal.valueOf(60);

  private MonthCalculator() {}

  /** One row per day of {@code month}; {@code stored} are the draft's days by date. */
  static List<DayRow> rows(
      EmployeeMonth month, TimesheetRule rule, Map<LocalDate, StoredDay> stored) {
    List<DayRow> rows = new ArrayList<>(month.days().size());
    for (DayInput day : month.days()) {
      StoredDay before = stored.get(day.date());
      rows.add(
          row(
              month,
              day,
              rule,
              before == null ? null : before.manual(),
              before != null && before.applyLeave()));
    }
    return rows;
  }

  /**
   * One day: the hand-set value {@code set} when there is one, else the computed value, with "Áp
   * dụng phép" turning the uncovered sessions into annual leave.
   */
  static DayRow row(
      EmployeeMonth month, DayInput day, TimesheetRule rule, Manual set, boolean applyLeave) {
    DayResult result =
        set == null
            ? DayEvaluator.evaluate(day, rule, applyLeave)
            : DayEvaluator.manual(
                day,
                rule,
                fit(set.codes(), Math.max(1, day.sessions().size())),
                set.lateMinutes(),
                set.earlyMinutes());
    BigDecimal approved = month.overtimeHours().get(day.date());
    if (approved != null && approved.signum() > 0) {
      result = result.withoutFlag(DayResult.Flag.PUNCH_ON_DAY_OFF);
    }
    return new DayRow(month.employee().id(), day.date(), result, overtime(day, approved));
  }

  /**
   * Overtime of a day (AC37): only with an approved request (Q8), and no more than the time stayed
   * after the last session, or the whole time punched on a day without sessions.
   */
  static BigDecimal overtime(DayInput day, BigDecimal approved) {
    if (approved == null || approved.signum() <= 0 || day.punches().size() < 2) {
      return BigDecimal.ZERO;
    }
    LocalDateTime in = day.punches().getFirst();
    LocalDateTime out = day.punches().getLast();
    LocalDateTime from = in;
    if (!day.holiday() && !day.sessions().isEmpty()) {
      ShiftSession last = day.sessions().getLast();
      LocalDate endDate = last.overnight() ? day.date().plusDays(1) : day.date();
      from = endDate.atTime(last.end());
    }
    long minutes = Math.max(0, Duration.between(from, out).toMinutes());
    BigDecimal actual =
        BigDecimal.valueOf(minutes).divide(MINUTES_PER_HOUR, 2, RoundingMode.HALF_UP);
    return actual.min(approved);
  }

  /** Units of {@code day} with neither work nor an approved absence: what "Áp dụng phép" covers. */
  static BigDecimal leaveUnits(DayInput day, TimesheetRule rule) {
    return DayEvaluator.evaluate(day, rule, false).uncoveredUnits();
  }

  /**
   * The hand-set codes for {@code sessions} sessions: when the shift changed since HR set the day,
   * the first code stands for every session so the hand-set value is still kept.
   */
  static List<String> fit(List<String> codes, int sessions) {
    return codes.size() == sessions ? codes : Collections.nCopies(sessions, codes.getFirst());
  }
}
