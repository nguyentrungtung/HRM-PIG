package vn.hrmpig.attendance.internal.service.timesheet;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import vn.hrmpig.attendance.ShiftSession;

/**
 * Everything needed to evaluate one day of one employee, already read from the database.
 *
 * @param date the work date
 * @param employed the date lies between the hire date and the termination date (AC20)
 * @param holiday a public holiday or a compensatory day off of the company (AC31)
 * @param sessions sessions of the employee's shift that day; empty = weekly day off (Q14)
 * @param grace allowed late/early minutes of the shift and the reduced hours of the employee
 * @param punches punches assigned to this work date
 * @param absences approved leave, statutory leave or business-trip requests covering the date
 * @param excuses what approved explanation or late/early requests forgive that day (AC15)
 */
public record DayInput(
    LocalDate date,
    boolean employed,
    boolean holiday,
    List<ShiftSession> sessions,
    Grace grace,
    List<LocalDateTime> punches,
    List<DayAbsence> absences,
    Set<Excuse> excuses) {

  /** What an approved request forgives on a day. */
  public enum Excuse {
    /** A late-arrival request: lateness does not count. */
    LATE,
    /** An early-leave request: early leave does not count. */
    EARLY,
    /** An attendance explanation: every open session counts as worked (AC15). */
    DAY
  }

  /**
   * Minutes forgiven before lateness and early leave count.
   *
   * @param lateMinutes the shift's late grace
   * @param earlyMinutes the shift's early-leave grace
   * @param reducedMinutes the employee's legal reduced hours that day (Q16, AC29)
   */
  public record Grace(int lateMinutes, int earlyMinutes, int reducedMinutes) {

    /** No grace at all. */
    public static final Grace NONE = new Grace(0, 0, 0);
  }

  /** Copies the lists; sessions are sorted morning first and punches by time. */
  public DayInput {
    sessions =
        sessions == null
            ? List.of()
            : sessions.stream().sorted(Comparator.comparing(ShiftSession::kind)).toList();
    punches = punches == null ? List.of() : punches.stream().sorted().toList();
    absences = absences == null ? List.of() : List.copyOf(absences);
    grace = grace == null ? Grace.NONE : grace;
    excuses = excuses == null || excuses.isEmpty() ? Set.of() : Set.copyOf(excuses);
  }
}
