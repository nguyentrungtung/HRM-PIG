package vn.hrmpig.attendance.internal.service.timesheet;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import vn.hrmpig.attendance.ShiftSession;
import vn.hrmpig.attendance.internal.service.timesheet.DayResult.Flag;

/**
 * Computes one day of the timesheet by session (TASK-036 §3 C). A pure function: everything it
 * needs is in {@link DayInput}.
 *
 * <p>Order: outside the employment, holiday, weekly day off, then each session is either covered by
 * an approved request or judged from the punches. The first and last punch are the arrival and the
 * departure; a session counts when they overlap it. Lateness is measured at the first worked
 * session and early leave at the last, after grace and the employee's reduced hours.
 */
public final class DayEvaluator {

  private DayEvaluator() {}

  /** Evaluates {@code day} under {@code rule}. */
  public static DayResult evaluate(DayInput day, TimesheetRule rule) {
    if (!day.employed()) {
      return dayOff(rule.symbol(TimesheetRule.OUTSIDE), Set.of());
    }
    Set<Flag> punchedOff = day.punches().isEmpty() ? Set.of() : Set.of(Flag.PUNCH_ON_DAY_OFF);
    if (day.holiday()) {
      return dayOff(rule.symbol(TimesheetRule.HOLIDAY), punchedOff);
    }
    if (day.sessions().isEmpty()) {
      return dayOff(rule.symbol(TimesheetRule.WEEKLY_OFF), punchedOff);
    }
    return new SessionDay(day, rule).result();
  }

  private static DayResult dayOff(String symbol, Set<Flag> flags) {
    return new DayResult(
        symbol,
        BigDecimal.ZERO,
        BigDecimal.ZERO,
        Map.of(),
        BigDecimal.ZERO,
        0,
        0,
        0,
        -1,
        false,
        flags);
  }

  /** The sessions of one workday and what happened in each of them. */
  private static final class SessionDay {

    private final DayInput day;
    private final TimesheetRule rule;
    private final List<ShiftSession> sessions;
    private final String[] codes;
    private final List<ShiftSession> open = new ArrayList<>();
    private int lateMinutes;
    private int earlyMinutes;
    private int lateStayMinutes;
    private boolean missingData;

    SessionDay(DayInput day, TimesheetRule rule) {
      this.day = day;
      this.rule = rule;
      this.sessions = day.sessions();
      this.codes = new String[sessions.size()];
      for (int i = 0; i < sessions.size(); i++) {
        ShiftSession session = sessions.get(i);
        codes[i] =
            day.absences().stream()
                .filter(a -> a.covers(session))
                .map(a -> a.kind().name())
                .findFirst()
                .orElse(null);
        if (codes[i] == null) {
          open.add(session);
        }
      }
    }

    DayResult result() {
      judgeOpenSessions();
      return new DayResult(
          symbol(),
          units(s -> true),
          units(TimesheetRule.WORK::equals),
          absenceUnits(),
          units(TimesheetRule.ABSENT::equals),
          lateMinutes,
          earlyMinutes,
          lateStayMinutes,
          rule.lateBucket(lateMinutes),
          missingData,
          open.isEmpty() && !day.punches().isEmpty() ? Set.of(Flag.PUNCH_ON_LEAVE) : Set.of());
    }

    private void judgeOpenSessions() {
      if (open.isEmpty()) {
        return;
      }
      List<LocalDateTime> punches = day.punches();
      if (day.excused()) {
        mark(open, TimesheetRule.WORK);
      } else if (punches.isEmpty()) {
        mark(open, TimesheetRule.ABSENT);
      } else if (punches.size() == 1) {
        markMissing(punches.getFirst());
      } else {
        judgeAttendance(punches.getFirst(), punches.getLast());
      }
    }

    /** One punch: before the middle of the open sessions it is an arrival (AC2, AC13). */
    private void markMissing(LocalDateTime punch) {
      LocalDateTime from = start(open.getFirst());
      LocalDateTime middle = from.plus(Duration.between(from, end(open.getLast())).dividedBy(2));
      mark(open, punch.isBefore(middle) ? TimesheetRule.MISSING_OUT : TimesheetRule.MISSING_IN);
      missingData = true;
    }

    private void judgeAttendance(LocalDateTime in, LocalDateTime out) {
      List<ShiftSession> worked = new ArrayList<>();
      for (ShiftSession s : open) {
        if (in.isBefore(end(s)) && out.isAfter(start(s))) {
          worked.add(s);
        }
      }
      if (worked.isEmpty()) {
        markMissing(in);
        return;
      }
      int reduced = day.grace().reducedMinutes();
      int rawLate = 0;
      while (!worked.isEmpty()) {
        rawLate = minutes(start(worked.getFirst()).plusMinutes(day.grace().lateMinutes()), in);
        lateMinutes = Math.max(0, rawLate - reduced);
        if (!loses(lateMinutes)) {
          break;
        }
        worked.removeFirst();
        lateMinutes = 0;
        rawLate = 0;
      }
      int left = reduced - Math.min(rawLate, reduced);
      while (!worked.isEmpty()) {
        int rawEarly = minutes(out, end(worked.getLast()).minusMinutes(day.grace().earlyMinutes()));
        earlyMinutes = Math.max(0, rawEarly - left);
        if (!loses(earlyMinutes)) {
          break;
        }
        worked.removeLast();
        earlyMinutes = 0;
      }
      lateStayMinutes = lateStay(worked, out);
      mark(open, TimesheetRule.ABSENT);
      mark(worked, TimesheetRule.WORK);
    }

    private int lateStay(List<ShiftSession> worked, LocalDateTime out) {
      if (worked.isEmpty() || !worked.getLast().equals(open.getLast())) {
        return 0;
      }
      int stayed = minutes(end(open.getLast()), out);
      return stayed > 0 && stayed >= rule.lateStayFromMinutes() ? stayed : 0;
    }

    private boolean loses(int minutes) {
      Integer limit = rule.loseSessionAfterMinutes();
      return limit != null && minutes > limit;
    }

    private void mark(List<ShiftSession> which, String code) {
      for (ShiftSession s : which) {
        codes[sessions.indexOf(s)] = code;
      }
    }

    /** {@code X}, {@code X/2} (one half absent), or both halves, morning first. */
    private String symbol() {
      String first = codes[0];
      if (codes.length == 1 || first.equals(codes[1])) {
        return rule.symbol(first);
      }
      String second = codes[1];
      if (TimesheetRule.ABSENT.equals(first)) {
        return rule.symbol(second) + "/2";
      }
      if (TimesheetRule.ABSENT.equals(second)) {
        return rule.symbol(first) + "/2";
      }
      return rule.symbol(first) + "/" + rule.symbol(second);
    }

    private BigDecimal units(Predicate<String> which) {
      BigDecimal total = BigDecimal.ZERO;
      for (int i = 0; i < codes.length; i++) {
        if (which.test(codes[i])) {
          total = total.add(sessions.get(i).units());
        }
      }
      return total;
    }

    private Map<AbsenceKind, BigDecimal> absenceUnits() {
      Map<AbsenceKind, BigDecimal> byKind = new EnumMap<>(AbsenceKind.class);
      for (AbsenceKind kind : AbsenceKind.values()) {
        BigDecimal value = units(kind.name()::equals);
        if (value.signum() > 0) {
          byKind.put(kind, value);
        }
      }
      return byKind;
    }

    private LocalDateTime start(ShiftSession s) {
      return day.date().atTime(s.start());
    }

    private LocalDateTime end(ShiftSession s) {
      LocalDate endDate = s.overnight() ? day.date().plusDays(1) : day.date();
      return endDate.atTime(s.end());
    }

    /** Whole minutes from {@code from} to {@code to}, 0 when {@code to} is not after it. */
    private static int minutes(LocalDateTime from, LocalDateTime to) {
      return to.isAfter(from) ? (int) Duration.between(from, to).toMinutes() : 0;
    }
  }
}
