package vn.hrmpig.attendance.internal.service.timesheet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import vn.hrmpig.attendance.ShiftSession;
import vn.hrmpig.attendance.ShiftSession.Kind;
import vn.hrmpig.attendance.internal.service.timesheet.DayResult.Flag;

/**
 * TASK-036 slice 2: one day of the timesheet from shift sessions, punches and approved requests.
 */
class DayEvaluatorTest {

  /** Monday 02/11/2026. */
  private static final LocalDate MONDAY = LocalDate.of(2026, 11, 2);

  private static final TimesheetRule RULE = TimesheetRule.defaults();

  @Test
  void countsLateBucketsAndTotalLateMinutes() {
    // AC11: buckets [10], shift 08:30-17:30, grace 0; in 08:35, 08:45, 08:39
    List<DayResult> days = new ArrayList<>();
    String[] arrivals = {"08:35", "08:45", "08:39"};
    for (int i = 0; i < arrivals.length; i++) {
      LocalDate date = MONDAY.plusDays(i);
      days.add(evaluate(day(date).punches(at(date, arrivals[i]), at(date, "17:30"))));
    }

    MonthTotals totals = MonthTotals.of(days, RULE);
    assertThat(totals.lateCounts()).containsExactly(2, 1);
    assertThat(totals.lateMinutes()).isEqualTo(29);
    assertThat(days.get(1).lateBucket()).isEqualTo(1);
    assertThat(days.get(0).symbol()).isEqualTo("X");
    assertThat(days.get(0).workUnits()).isEqualByComparingTo("1");
  }

  @Test
  void sumsEarlyLeaveAndLateStayMinutes() {
    // AC12: shift ends 17:30; out 17:10 one day and 18:00 another
    LocalDate tuesday = MONDAY.plusDays(1);
    DayResult early = evaluate(day(MONDAY).punches(at(MONDAY, "08:30"), at(MONDAY, "17:10")));
    DayResult stay = evaluate(day(tuesday).punches(at(tuesday, "08:30"), at(tuesday, "18:00")));

    MonthTotals totals = MonthTotals.of(List.of(early, stay), RULE);
    assertThat(totals.earlyMinutes()).isEqualTo(20);
    assertThat(totals.earlyCount()).isEqualTo(1);
    assertThat(totals.lateStayMinutes()).isEqualTo(30);
    assertThat(stay.earlyMinutes()).isZero();
  }

  @Test
  void singlePunchBeforeTheMiddleIsArrivalWithoutDeparture() {
    // AC2: in without out, no explanation → 0 units, KR, missing data
    DayResult result = evaluate(day(MONDAY).punches(at(MONDAY, "08:25")));

    assertThat(result.symbol()).isEqualTo("KR");
    assertThat(result.workUnits()).isEqualByComparingTo("0");
    assertThat(result.missingData()).isTrue();
  }

  @Test
  void singlePunchAfterTheMiddleIsDepartureWithoutArrival() {
    // AC13: one punch 17:42 in 08:30-17:30 → KV
    DayResult result = evaluate(day(MONDAY).punches(at(MONDAY, "17:42")));

    assertThat(result.symbol()).isEqualTo("KV");
    assertThat(result.workUnits()).isEqualByComparingTo("0");
    assertThat(result.missingData()).isTrue();
    assertThat(result.lateMinutes()).isZero();
  }

  @Test
  void anApprovedExplanationGivesTheFullDay() {
    // AC15 (day part): the approved explanation of a KR day counts the whole day
    DayResult result = evaluate(day(MONDAY).punches(at(MONDAY, "08:50")).excused());

    assertThat(result.symbol()).isEqualTo("X");
    assertThat(result.workUnits()).isEqualByComparingTo("1");
    assertThat(result.missingData()).isFalse();
    assertThat(result.lateMinutes()).isZero();
  }

  @Test
  void anApprovedLateRequestForgivesOnlyTheLateness() {
    DayResult result =
        evaluate(
            day(MONDAY)
                .excuse(DayInput.Excuse.LATE)
                .punches(at(MONDAY, "09:10"), at(MONDAY, "17:00")));

    assertThat(result.lateMinutes()).isZero();
    assertThat(result.earlyMinutes()).isEqualTo(30);
    assertThat(result.symbol()).isEqualTo("X");
  }

  @Test
  void approvedLeaveOrTripWithoutPunchesIsNotAnAbsence() {
    // AC14: CT / P / Ô, not V
    assertThat(evaluate(day(MONDAY).fullDay(AbsenceKind.BUSINESS_TRIP)).symbol()).isEqualTo("CT");
    assertThat(evaluate(day(MONDAY).fullDay(AbsenceKind.ANNUAL)).symbol()).isEqualTo("P");
    DayResult sick = evaluate(day(MONDAY).fullDay(AbsenceKind.SICK));
    assertThat(sick.symbol()).isEqualTo("Ô");
    assertThat(sick.absentUnits()).isEqualByComparingTo("0");
    assertThat(sick.absenceUnits()).containsEntry(AbsenceKind.SICK, new BigDecimal("1.0"));

    DayResult absent = evaluate(day(MONDAY));
    assertThat(absent.symbol()).isEqualTo("V");
    assertThat(absent.absentUnits()).isEqualByComparingTo("1");
  }

  @Test
  void punchesOnLeaveDayKeepTheLeaveAndRaiseFlag() {
    // AC35
    DayResult result =
        evaluate(
            day(MONDAY)
                .fullDay(AbsenceKind.ANNUAL)
                .punches(at(MONDAY, "08:30"), at(MONDAY, "17:30")));

    assertThat(result.symbol()).isEqualTo("P");
    assertThat(result.workUnits()).isEqualByComparingTo("0");
    assertThat(result.flags()).containsExactly(Flag.PUNCH_ON_LEAVE);
  }

  @Test
  void holidaysAndWeeklyDaysOffWinOverPunches() {
    // AC38 (flag part): punches without an overtime request keep L / NT
    LocalDate sunday = MONDAY.minusDays(1);
    DayResult holiday =
        evaluate(day(MONDAY).holiday().punches(at(MONDAY, "08:30"), at(MONDAY, "17:30")));
    DayResult weeklyOff = evaluate(day(sunday).sessions(List.of()).punches(at(sunday, "08:30")));

    assertThat(holiday.symbol()).isEqualTo("L");
    assertThat(holiday.flags()).containsExactly(Flag.PUNCH_ON_DAY_OFF);
    assertThat(weeklyOff.symbol()).isEqualTo("NT");
    assertThat(weeklyOff.missingData()).isFalse();
  }

  @Test
  void daysOutsideTheEmploymentAreNeitherWorkNorAbsence() {
    // AC20
    DayResult result = evaluate(day(MONDAY).notEmployed());

    assertThat(result.symbol()).isEqualTo("—");
    assertThat(result.absentUnits()).isEqualByComparingTo("0");
    assertThat(result.standardUnits()).isEqualByComparingTo("0");
  }

  @Test
  void saturdayMorningIsHalfUnitWithoutEarlyLeave() {
    // AC23: Saturday has only 08:30-12:00; 08:28-12:05
    LocalDate saturday = MONDAY.plusDays(5);
    DayResult result =
        evaluate(
            day(saturday)
                .sessions(List.of(session(DayOfWeek.SATURDAY, Kind.MORNING, "08:30", "12:00")))
                .punches(at(saturday, "08:28"), at(saturday, "12:05")));

    assertThat(result.symbol()).isEqualTo("X");
    assertThat(result.workUnits()).isEqualByComparingTo("0.5");
    assertThat(result.standardUnits()).isEqualByComparingTo("0.5");
    assertThat(result.earlyMinutes()).isZero();
    assertThat(result.lateMinutes()).isZero();
  }

  @Test
  void morningLeaveAndAfternoonWorkMakeHalfAndHalf() {
    // AC24: approved morning leave, 13:25-17:35
    DayResult result =
        evaluate(
            day(MONDAY)
                .absence(new DayAbsence(AbsenceKind.ANNUAL, true, false))
                .punches(at(MONDAY, "13:25"), at(MONDAY, "17:35")));

    assertThat(result.symbol()).isEqualTo("P/X");
    assertThat(result.workUnits()).isEqualByComparingTo("0.5");
    assertThat(result.absenceUnits()).containsEntry(AbsenceKind.ANNUAL, new BigDecimal("0.5"));
    assertThat(result.lateMinutes()).isZero();
    assertThat(result.flags()).isEmpty();
  }

  @Test
  void sundayInSevenDayShiftIsOrdinaryWorkday() {
    // AC26
    LocalDate sunday = MONDAY.minusDays(1);
    DayResult result =
        evaluate(
            day(sunday)
                .sessions(
                    List.of(
                        session(DayOfWeek.SUNDAY, Kind.MORNING, "08:30", "12:00"),
                        session(DayOfWeek.SUNDAY, Kind.AFTERNOON, "13:30", "17:30")))
                .punches(at(sunday, "08:30"), at(sunday, "17:30")));

    assertThat(result.symbol()).isEqualTo("X");
    assertThat(result.workUnits()).isEqualByComparingTo("1");
  }

  @Test
  void beingVeryLateLosesTheMorningInsteadOfCountingMinutes() {
    // AC27: lose a session past 120 minutes; in 10:40 for 08:30
    TimesheetRule rule = RULE.withLoseSessionAfterMinutes(120);
    DayResult result =
        DayEvaluator.evaluate(
            day(MONDAY).punches(at(MONDAY, "10:40"), at(MONDAY, "17:30")).build(), rule);

    assertThat(result.symbol()).isEqualTo("X/2");
    assertThat(result.workUnits()).isEqualByComparingTo("0.5");
    assertThat(result.absentUnits()).isEqualByComparingTo("0.5");
    assertThat(result.lateMinutes()).isZero();

    DayResult switchedOff = evaluate(day(MONDAY).punches(at(MONDAY, "10:40"), at(MONDAY, "17:30")));
    assertThat(switchedOff.symbol()).isEqualTo("X");
    assertThat(switchedOff.lateMinutes()).isEqualTo(130);
  }

  @Test
  void reducedHoursComeOffTheLateMinutesFirst() {
    // AC29: 60 minutes for nursing; 09:20 → 0, 09:31 → 1
    DayResult within =
        evaluate(day(MONDAY).reducedMinutes(60).punches(at(MONDAY, "09:20"), at(MONDAY, "17:30")));
    DayResult over =
        evaluate(day(MONDAY).reducedMinutes(60).punches(at(MONDAY, "09:31"), at(MONDAY, "17:30")));
    DayResult rest =
        evaluate(day(MONDAY).reducedMinutes(60).punches(at(MONDAY, "08:50"), at(MONDAY, "17:00")));

    assertThat(within.lateMinutes()).isZero();
    assertThat(over.lateMinutes()).isEqualTo(1);
    assertThat(rest.lateMinutes()).isZero();
    // 20 late + 30 early: the 40 minutes left after the late ones cover the early leave
    assertThat(rest.earlyMinutes()).isZero();
  }

  @Test
  void graceMinutesAreAllowedBeforeCountingLate() {
    DayResult result =
        evaluate(
            day(MONDAY)
                .lateGrace(5)
                .earlyGrace(5)
                .punches(at(MONDAY, "08:34"), at(MONDAY, "17:26")));

    assertThat(result.lateMinutes()).isZero();
    assertThat(result.earlyMinutes()).isZero();
  }

  @Test
  void arrivingAfterTheMorningEndsCountsOnlyTheAfternoon() {
    DayResult result = evaluate(day(MONDAY).punches(at(MONDAY, "13:00"), at(MONDAY, "17:30")));

    assertThat(result.symbol()).isEqualTo("X/2");
    assertThat(result.lateMinutes()).isZero();
  }

  @Test
  void companySymbolsReplaceTheDefaults() {
    TimesheetRule rule = RULE.withSymbols(Map.of("WORK", "+"));
    DayResult result =
        DayEvaluator.evaluate(
            day(MONDAY).punches(at(MONDAY, "08:30"), at(MONDAY, "17:30")).build(), rule);

    assertThat(result.symbol()).isEqualTo("+");
  }

  @Test
  void handSetDayFollowsItsCodesAndKeepsTheStandard() {
    // AC17: HR sets a morning of leave and an afternoon of work on a day without punches
    DayResult result =
        DayEvaluator.manual(day(MONDAY).build(), RULE, List.of("ANNUAL", "WORK"), 12, 0);

    assertThat(result.symbol()).isEqualTo("P/X");
    assertThat(result.standardUnits()).isEqualByComparingTo("1");
    assertThat(result.workUnits()).isEqualByComparingTo("0.5");
    assertThat(result.absenceUnits()).containsEntry(AbsenceKind.ANNUAL, new BigDecimal("0.5"));
    assertThat(result.lateMinutes()).isEqualTo(12);
    assertThat(result.lateBucket()).isEqualTo(1);
  }

  @Test
  void handSetWorkOnDayOffCountsWithoutStandard() {
    // a Sunday worked, set by hand: one code, a full unit, nothing expected
    LocalDate sunday = MONDAY.minusDays(1);
    DayResult result =
        DayEvaluator.manual(day(sunday).sessions(List.of()).build(), RULE, List.of("WORK"), 0, 0);

    assertThat(result.symbol()).isEqualTo("X");
    assertThat(result.workUnits()).isEqualByComparingTo("1");
    assertThat(result.standardUnits()).isZero();
  }

  @Test
  void handSetDayRefusesUnknownCodesOrWrongCount() {
    assertThat(DayEvaluator.settable("ANNUAL")).isTrue();
    assertThat(DayEvaluator.settable("HOLIDAY")).isFalse();
    assertThatThrownBy(() -> DayEvaluator.manual(day(MONDAY).build(), RULE, List.of("WORK"), 0, 0))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void handSetCodesStillApplyAfterTheShiftChanged() {
    assertThat(MonthCalculator.fit(List.of("ANNUAL", "WORK"), 1)).containsExactly("ANNUAL");
    assertThat(MonthCalculator.fit(List.of("SICK"), 2)).containsExactly("SICK", "SICK");
    assertThat(MonthCalculator.fit(List.of("WORK", "ABSENT"), 2)).containsExactly("WORK", "ABSENT");
  }

  @Test
  void applyLeaveTurnsTheUncoveredSessionsIntoAnnualLeave() {
    // AC18: worked the morning only; the afternoon becomes P, no missing data
    DayInput half = day(MONDAY).punches(at(MONDAY, "08:30"), at(MONDAY, "12:00")).build();
    assertThat(MonthCalculator.leaveUnits(half, RULE)).isEqualByComparingTo("0.5");
    DayResult plain = DayEvaluator.evaluate(half, RULE, false);
    DayResult applied = DayEvaluator.evaluate(half, RULE, true);

    assertThat(plain.uncoveredUnits()).isEqualByComparingTo("0.5");
    assertThat(applied.absenceUnits()).containsEntry(AbsenceKind.ANNUAL, new BigDecimal("0.5"));
    assertThat(applied.uncoveredUnits()).isZero();
    assertThat(applied.missingData()).isFalse();
    assertThat(MonthCalculator.leaveUnits(day(MONDAY).fullDay(AbsenceKind.SICK).build(), RULE))
        .isZero();
  }

  @Test
  void holidayOnWorkingDayIsPaidUnits() {
    // AC31, AC40
    DayResult holiday = evaluate(day(MONDAY).holiday());
    DayResult sunday = evaluate(day(MONDAY.minusDays(1)).sessions(List.of()).holiday());

    assertThat(holiday.holidayUnits()).isEqualByComparingTo("1");
    assertThat(holiday.absentUnits()).isZero();
    assertThat(sunday.holidayUnits()).isZero();
    MonthTotals totals = MonthTotals.of(List.of(holiday), RULE);
    assertThat(totals.holidayUnits()).isEqualByComparingTo("1");
    assertThat(totals.paidUnits()).isEqualByComparingTo("1");
  }

  @Test
  void overtimeIsTheSmallerOfApprovedAndStayed() {
    // AC37: shift ends 17:30, out 19:00
    DayInput stayed = day(MONDAY).punches(at(MONDAY, "08:30"), at(MONDAY, "19:00")).build();
    assertThat(MonthCalculator.overtime(stayed, new BigDecimal("3"))).isEqualByComparingTo("1.5");
    assertThat(MonthCalculator.overtime(stayed, new BigDecimal("1"))).isEqualByComparingTo("1");
    assertThat(MonthCalculator.overtime(stayed, null)).isZero();
    // a day without sessions: the whole time punched
    LocalDate sunday = MONDAY.minusDays(1);
    DayInput weekend =
        day(sunday).sessions(List.of()).punches(at(sunday, "08:00"), at(sunday, "12:30")).build();
    assertThat(MonthCalculator.overtime(weekend, new BigDecimal("8"))).isEqualByComparingTo("4.5");
    assertThat(MonthCalculator.overtime(day(MONDAY).build(), BigDecimal.TEN)).isZero();
  }

  @Test
  void fourteenUnpaidUnitsMeanNoSocialInsurance() {
    // AC33
    List<DayResult> days = new ArrayList<>();
    for (int i = 0; i < 14; i++) {
      days.add(evaluate(day(MONDAY).fullDay(AbsenceKind.UNPAID)));
    }
    assertThat(MonthTotals.of(days.subList(0, 13), RULE).noSocialInsurance()).isFalse();
    MonthTotals totals = MonthTotals.of(days, RULE);
    assertThat(totals.noSocialInsurance()).isTrue();
    assertThat(totals.unpaidUnits()).isEqualByComparingTo("14");
    assertThat(totals.paidUnits()).isZero();
  }

  private static DayResult evaluate(DayInputBuilder builder) {
    return DayEvaluator.evaluate(builder.build(), RULE);
  }

  private static LocalDateTime at(LocalDate date, String time) {
    return date.atTime(LocalTime.parse(time));
  }

  private static ShiftSession session(DayOfWeek dow, Kind kind, String start, String end) {
    return new ShiftSession(dow.getValue(), kind, LocalTime.parse(start), LocalTime.parse(end));
  }

  private static DayInputBuilder day(LocalDate date) {
    return new DayInputBuilder(date);
  }

  /** Office day 08:30-12:00 + 13:30-17:30 unless replaced. */
  private static final class DayInputBuilder {
    private final LocalDate date;
    private List<ShiftSession> sessions;
    private final List<LocalDateTime> punches = new ArrayList<>();
    private final List<DayAbsence> absences = new ArrayList<>();
    private boolean employed = true;
    private boolean holiday;
    private final Set<DayInput.Excuse> excuses = EnumSet.noneOf(DayInput.Excuse.class);
    private int reducedMinutes;
    private int lateGrace;
    private int earlyGrace;

    DayInputBuilder(LocalDate date) {
      this.date = date;
      this.sessions =
          List.of(
              session(date.getDayOfWeek(), Kind.MORNING, "08:30", "12:00"),
              session(date.getDayOfWeek(), Kind.AFTERNOON, "13:30", "17:30"));
    }

    DayInputBuilder sessions(List<ShiftSession> value) {
      sessions = value;
      return this;
    }

    DayInputBuilder punches(LocalDateTime... value) {
      punches.addAll(List.of(value));
      return this;
    }

    DayInputBuilder fullDay(AbsenceKind kind) {
      return absence(new DayAbsence(kind, true, true));
    }

    DayInputBuilder absence(DayAbsence value) {
      absences.add(value);
      return this;
    }

    DayInputBuilder notEmployed() {
      employed = false;
      return this;
    }

    DayInputBuilder holiday() {
      holiday = true;
      return this;
    }

    DayInputBuilder excused() {
      return excuse(DayInput.Excuse.DAY);
    }

    DayInputBuilder excuse(DayInput.Excuse value) {
      excuses.add(value);
      return this;
    }

    DayInputBuilder reducedMinutes(int value) {
      reducedMinutes = value;
      return this;
    }

    DayInputBuilder lateGrace(int value) {
      lateGrace = value;
      return this;
    }

    DayInputBuilder earlyGrace(int value) {
      earlyGrace = value;
      return this;
    }

    DayInput build() {
      return new DayInput(
          date,
          employed,
          holiday,
          sessions,
          new DayInput.Grace(lateGrace, earlyGrace, reducedMinutes),
          punches,
          absences,
          excuses);
    }
  }
}
