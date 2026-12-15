package vn.hrmpig.attendance.internal.service.timesheet;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import vn.hrmpig.attendance.internal.service.timesheet.MonthInputs.EmployeeMonth;
import vn.hrmpig.attendance.internal.service.timesheet.TimesheetDayStore.DayRow;
import vn.hrmpig.attendance.internal.service.timesheet.TimesheetDayStore.Manual;

/** Evaluates every day of an employee's month, honouring the days HR set by hand (AC17). */
final class MonthCalculator {

  private MonthCalculator() {}

  /** One row per day of {@code month}; a hand-set day is evaluated from its codes. */
  static List<DayRow> rows(EmployeeMonth month, TimesheetRule rule, Map<LocalDate, Manual> manual) {
    List<DayRow> rows = new ArrayList<>(month.days().size());
    for (DayInput day : month.days()) {
      Manual set = manual.get(day.date());
      DayResult result =
          set == null
              ? DayEvaluator.evaluate(day, rule)
              : DayEvaluator.manual(
                  day,
                  rule,
                  fit(set.codes(), Math.max(1, day.sessions().size())),
                  set.lateMinutes(),
                  set.earlyMinutes());
      rows.add(
          new DayRow(
              month.employee().id(), day.date(), result, month.overtimeHours().get(day.date())));
    }
    return rows;
  }

  /**
   * The hand-set codes for {@code sessions} sessions: when the shift changed since HR set the day,
   * the first code stands for every session so the hand-set value is still kept.
   */
  static List<String> fit(List<String> codes, int sessions) {
    return codes.size() == sessions ? codes : Collections.nCopies(sessions, codes.getFirst());
  }
}
