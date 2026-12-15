package vn.hrmpig.attendance.internal.service.timesheet;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import vn.hrmpig.attendance.ShiftSession;

/**
 * Reads the first and last punch of a workday against its open sessions: which sessions were
 * worked, how late and how early (after grace, reduced hours and excuses), and the late stay.
 */
final class PunchJudge {

  /** What the punches say: sessions worked, and the minutes counted against or for the day. */
  record Judgement(List<ShiftSession> worked, int lateMinutes, int earlyMinutes, int lateStay) {}

  private final DayInput day;
  private final TimesheetRule rule;

  PunchJudge(DayInput day, TimesheetRule rule) {
    this.day = day;
    this.rule = rule;
  }

  /** {@code null} when the punches overlap none of the open sessions. */
  Judgement judge(List<ShiftSession> open, LocalDateTime in, LocalDateTime out) {
    List<ShiftSession> worked = new ArrayList<>();
    for (ShiftSession s : open) {
      if (in.isBefore(end(s)) && out.isAfter(start(s))) {
        worked.add(s);
      }
    }
    if (worked.isEmpty()) {
      return null;
    }
    int reduced = day.grace().reducedMinutes();
    int rawLate = 0;
    int late = 0;
    while (!worked.isEmpty()) {
      rawLate = minutes(start(worked.getFirst()).plusMinutes(day.grace().lateMinutes()), in);
      late = excused(DayInput.Excuse.LATE) ? 0 : Math.max(0, rawLate - reduced);
      if (!loses(late)) {
        break;
      }
      worked.removeFirst();
      late = 0;
      rawLate = 0;
    }
    int early = early(worked, out, reduced - Math.min(rawLate, reduced));
    return new Judgement(worked, late, early, lateStay(open, worked, out));
  }

  /** Drops sessions left too early from the end of {@code worked}; returns the minutes early. */
  private int early(List<ShiftSession> worked, LocalDateTime out, int reductionLeft) {
    while (!worked.isEmpty()) {
      int rawEarly = minutes(out, end(worked.getLast()).minusMinutes(day.grace().earlyMinutes()));
      int early = excused(DayInput.Excuse.EARLY) ? 0 : Math.max(0, rawEarly - reductionLeft);
      if (!loses(early)) {
        return early;
      }
      worked.removeLast();
    }
    return 0;
  }

  private int lateStay(List<ShiftSession> open, List<ShiftSession> worked, LocalDateTime out) {
    if (worked.isEmpty() || !worked.getLast().equals(open.getLast())) {
      return 0;
    }
    int stayed = minutes(end(open.getLast()), out);
    return stayed > 0 && stayed >= rule.lateStayFromMinutes() ? stayed : 0;
  }

  private boolean excused(DayInput.Excuse excuse) {
    return day.excuses().contains(excuse);
  }

  private boolean loses(int minutes) {
    Integer limit = rule.loseSessionAfterMinutes();
    return limit != null && minutes > limit;
  }

  LocalDateTime start(ShiftSession s) {
    return day.date().atTime(s.start());
  }

  LocalDateTime end(ShiftSession s) {
    LocalDate endDate = s.overnight() ? day.date().plusDays(1) : day.date();
    return endDate.atTime(s.end());
  }

  /** Whole minutes from {@code from} to {@code to}, 0 when {@code to} is not after it. */
  private static int minutes(LocalDateTime from, LocalDateTime to) {
    return to.isAfter(from) ? (int) Duration.between(from, to).toMinutes() : 0;
  }
}
