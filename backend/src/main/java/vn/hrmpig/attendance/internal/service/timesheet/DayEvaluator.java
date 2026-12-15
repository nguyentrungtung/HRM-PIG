package vn.hrmpig.attendance.internal.service.timesheet;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Arrays;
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

  private static final Set<String> SETTABLE =
      Set.of(
          TimesheetRule.WORK,
          TimesheetRule.ABSENT,
          TimesheetRule.MISSING_OUT,
          TimesheetRule.MISSING_IN);

  private DayEvaluator() {}

  /** Evaluates {@code day} under {@code rule}. */
  public static DayResult evaluate(DayInput day, TimesheetRule rule) {
    return evaluate(day, rule, false);
  }

  /**
   * Evaluates {@code day}; with {@code applyLeave} the sessions left absent or with a missing punch
   * become annual leave (AC18, HR ticked "Áp dụng phép").
   */
  public static DayResult evaluate(DayInput day, TimesheetRule rule, boolean applyLeave) {
    if (!day.employed()) {
      return dayOff(rule.symbol(TimesheetRule.OUTSIDE), Set.of(), BigDecimal.ZERO);
    }
    Set<Flag> punchedOff = day.punches().isEmpty() ? Set.of() : Set.of(Flag.PUNCH_ON_DAY_OFF);
    if (day.holiday()) {
      // a paid day off: worth the units the shift would have had (AC31, AC40)
      BigDecimal units =
          day.sessions().stream().map(ShiftSession::units).reduce(BigDecimal.ZERO, BigDecimal::add);
      return dayOff(rule.symbol(TimesheetRule.HOLIDAY), punchedOff, units);
    }
    if (day.sessions().isEmpty()) {
      return dayOff(rule.symbol(TimesheetRule.WEEKLY_OFF), punchedOff, BigDecimal.ZERO);
    }
    return new SessionDay(day, rule).result(applyLeave);
  }

  /** Codes HR may set on a session by hand (AC17). */
  public static boolean settable(String code) {
    return SETTABLE.contains(code) || AbsenceKind.byName(code).isPresent();
  }

  /**
   * A day HR set by hand (AC17): one code per session, morning first (one code when the day has no
   * session), and the late and early minutes as given. The standard units stay those of the day.
   */
  public static DayResult manual(
      DayInput day, TimesheetRule rule, List<String> codes, int late, int early) {
    BigDecimal standard = evaluate(day, rule).standardUnits();
    List<ShiftSession> sessions =
        day.sessions().isEmpty()
            ? List.of(
                new ShiftSession(
                    day.date().getDayOfWeek().getValue(),
                    ShiftSession.Kind.FULL,
                    LocalTime.MIDNIGHT,
                    LocalTime.MIDNIGHT))
            : day.sessions();
    if (codes.size() != sessions.size() || !codes.stream().allMatch(DayEvaluator::settable)) {
      throw new IllegalArgumentException("one settable code per session expected: " + codes);
    }
    return new SessionDay(day, rule, sessions, codes).manualResult(standard, late, early);
  }

  private static DayResult dayOff(String symbol, Set<Flag> flags, BigDecimal holidayUnits) {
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
        flags,
        holidayUnits);
  }

  /** The sessions of one workday and what happened in each of them. */
  private static final class SessionDay {

    private final DayInput day;
    private final TimesheetRule rule;
    private final List<ShiftSession> sessions;
    private final String[] codes;
    private final List<ShiftSession> open = new ArrayList<>();
    private final PunchJudge judge;
    private int lateMinutes;
    private int earlyMinutes;
    private int lateStayMinutes;
    private boolean missingData;

    SessionDay(DayInput day, TimesheetRule rule, List<ShiftSession> sessions, List<String> codes) {
      this.day = day;
      this.rule = rule;
      this.sessions = sessions;
      this.codes = codes.toArray(new String[0]);
      this.judge = new PunchJudge(day, rule);
    }

    SessionDay(DayInput day, TimesheetRule rule) {
      this.day = day;
      this.rule = rule;
      this.sessions = day.sessions();
      this.codes = new String[sessions.size()];
      this.judge = new PunchJudge(day, rule);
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

    DayResult result(boolean applyLeave) {
      judgeOpenSessions();
      if (applyLeave) {
        for (int i = 0; i < codes.length; i++) {
          if (!TimesheetRule.WORK.equals(codes[i]) && AbsenceKind.byName(codes[i]).isEmpty()) {
            codes[i] = AbsenceKind.ANNUAL.name();
          }
        }
        missingData = false;
      }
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
          open.isEmpty() && !day.punches().isEmpty() ? Set.of(Flag.PUNCH_ON_LEAVE) : Set.of(),
          BigDecimal.ZERO);
    }

    DayResult manualResult(BigDecimal standard, int late, int early) {
      boolean missing =
          Arrays.stream(codes)
              .anyMatch(
                  c -> TimesheetRule.MISSING_IN.equals(c) || TimesheetRule.MISSING_OUT.equals(c));
      return new DayResult(
          symbol(),
          standard,
          units(TimesheetRule.WORK::equals),
          absenceUnits(),
          units(TimesheetRule.ABSENT::equals),
          late,
          early,
          0,
          rule.lateBucket(late),
          missing,
          Set.of(),
          BigDecimal.ZERO);
    }

    private void judgeOpenSessions() {
      if (open.isEmpty()) {
        return;
      }
      List<LocalDateTime> punches = day.punches();
      if (day.excuses().contains(DayInput.Excuse.DAY)) {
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
      LocalDateTime from = judge.start(open.getFirst());
      LocalDateTime middle =
          from.plus(Duration.between(from, judge.end(open.getLast())).dividedBy(2));
      mark(open, punch.isBefore(middle) ? TimesheetRule.MISSING_OUT : TimesheetRule.MISSING_IN);
      missingData = true;
    }

    private void judgeAttendance(LocalDateTime in, LocalDateTime out) {
      PunchJudge.Judgement judged = judge.judge(open, in, out);
      if (judged == null) {
        markMissing(in);
        return;
      }
      lateMinutes = judged.lateMinutes();
      earlyMinutes = judged.earlyMinutes();
      lateStayMinutes = judged.lateStay();
      mark(open, TimesheetRule.ABSENT);
      mark(judged.worked(), TimesheetRule.WORK);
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
  }
}
