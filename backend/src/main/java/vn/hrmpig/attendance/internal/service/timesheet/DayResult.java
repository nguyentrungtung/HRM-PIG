package vn.hrmpig.attendance.internal.service.timesheet;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Set;

/**
 * One day of the timesheet (TASK-036 §3 C).
 *
 * @param symbol what the cell shows, e.g. {@code X}, {@code X/2}, {@code P/X}, {@code KR}
 * @param standardUnits units the shift expects that day (0 outside the employment or on days off)
 * @param workUnits units worked
 * @param absenceUnits units covered by approved requests, by kind
 * @param absentUnits units absent without a request
 * @param lateMinutes minutes late at the first worked session
 * @param earlyMinutes minutes left early at the last worked session
 * @param lateStayMinutes minutes stayed after the last session (statistics only, AC37)
 * @param lateBucket index of the late bucket ({@code -1} when on time)
 * @param missingData an arrival or departure punch is missing
 * @param flags things HR should look at
 */
public record DayResult(
    String symbol,
    BigDecimal standardUnits,
    BigDecimal workUnits,
    Map<AbsenceKind, BigDecimal> absenceUnits,
    BigDecimal absentUnits,
    int lateMinutes,
    int earlyMinutes,
    int lateStayMinutes,
    int lateBucket,
    boolean missingData,
    Set<Flag> flags) {

  /** Things HR should look at on a day. */
  public enum Flag {
    /** Punches on a day fully covered by approved leave or a business trip (AC35). */
    PUNCH_ON_LEAVE,
    /** Punches on a holiday or a weekly day off without an overtime request (AC38). */
    PUNCH_ON_DAY_OFF
  }

  /** Copies the collections. */
  public DayResult {
    absenceUnits = Map.copyOf(absenceUnits);
    flags = Set.copyOf(flags);
  }
}
