package vn.hrmpig.attendance.internal.service.schedule;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.hrmpig.attendance.ShiftSession;
import vn.hrmpig.attendance.ShiftSession.Kind;
import vn.hrmpig.attendance.ShiftSpec;
import vn.hrmpig.shared.BusinessException;

/** Shifts split into morning/afternoon sessions per weekday (TASK-036 AC23, AC26, Q11, Q14). */
class ShiftSessionsTest {

  private static final Set<Integer> SUNDAY_OFF = Set.of(7);

  private static LocalTime time(String hhmm) {
    return LocalTime.parse(hhmm);
  }

  /** Office shift: Mon–Fri 08:30–12:00 + 13:30–17:30, Saturday morning only. */
  static ShiftSpec office() {
    List<ShiftSession> sessions = new ArrayList<>();
    for (int dow = 1; dow <= 5; dow++) {
      sessions.add(new ShiftSession(dow, Kind.MORNING, time("08:30"), time("12:00")));
      sessions.add(new ShiftSession(dow, Kind.AFTERNOON, time("13:30"), time("17:30")));
    }
    sessions.add(new ShiftSession(6, Kind.MORNING, time("08:30"), time("12:00")));
    return new ShiftSpec(
        UUID.randomUUID(), "Hành chính", time("08:30"), time("17:30"), 90, 0, 0, sessions);
  }

  /** Warehouse shift: all seven days, 07:30–11:30 + 13:00–17:30. */
  static ShiftSpec warehouse() {
    List<ShiftSession> sessions = new ArrayList<>();
    for (int dow = 1; dow <= 7; dow++) {
      sessions.add(new ShiftSession(dow, Kind.MORNING, time("07:30"), time("11:30")));
      sessions.add(new ShiftSession(dow, Kind.AFTERNOON, time("13:00"), time("17:30")));
    }
    return new ShiftSpec(
        UUID.randomUUID(), "Kho", time("07:30"), time("17:30"), 90, 0, 0, sessions);
  }

  @Test
  void saturdayHasOnlyMorningWorthHalfDay() {
    ShiftSpec office = office();

    assertThat(office.sessionsOn(DayOfWeek.SATURDAY, SUNDAY_OFF))
        .extracting(ShiftSession::kind)
        .containsExactly(Kind.MORNING);
    assertThat(office.unitsOn(DayOfWeek.SATURDAY, SUNDAY_OFF)).isEqualByComparingTo("0.5");
    assertThat(office.unitsOn(DayOfWeek.MONDAY, SUNDAY_OFF)).isEqualByComparingTo("1");
    assertThat(office.sessionsOn(DayOfWeek.SUNDAY, Set.of())).isEmpty();
  }

  @Test
  void warehouseSundayIsWorkdayEvenWhenCompanyRestsOnSunday() {
    assertThat(warehouse().unitsOn(DayOfWeek.SUNDAY, SUNDAY_OFF)).isEqualByComparingTo("1");
  }

  @Test
  void legacyShiftWithoutSessionsSplitsAtTheBreakAndFollowsCompanyDaysOff() {
    // 08:00–17:00 with a 60-minute break: 4h morning, 1h break, 4h afternoon
    ShiftSpec legacy =
        new ShiftSpec(UUID.randomUUID(), "Cũ", time("08:00"), time("17:00"), 60, 5, 5);

    List<ShiftSession> monday = legacy.sessionsOn(DayOfWeek.MONDAY, SUNDAY_OFF);

    assertThat(monday)
        .containsExactly(
            new ShiftSession(1, Kind.MORNING, time("08:00"), time("12:00")),
            new ShiftSession(1, Kind.AFTERNOON, time("13:00"), time("17:00")));
    assertThat(legacy.sessionsOn(DayOfWeek.SUNDAY, SUNDAY_OFF)).isEmpty();
  }

  @Test
  void legacyOvernightShiftIsOneFullSession() {
    ShiftSpec night =
        new ShiftSpec(UUID.randomUUID(), "Đêm", time("22:00"), time("06:00"), 30, 0, 0);

    assertThat(night.sessionsOn(DayOfWeek.TUESDAY, Set.of()))
        .containsExactly(new ShiftSession(2, Kind.FULL, time("22:00"), time("06:00")));
    assertThat(night.unitsOn(DayOfWeek.TUESDAY, Set.of())).isEqualByComparingTo("1");
  }

  @Test
  void standardUnitsCountSaturdayMorningAsHalf() {
    // March 2027: 23 weekdays Mon–Fri, 4 Saturdays, 4 Sundays; one holiday on Friday 26/03
    ShiftSpec office = office();
    YearMonth march = YearMonth.of(2027, 3);

    BigDecimal units =
        WorkCalendarCalculator.standardUnits(
            march, date -> Optional.of(office), SUNDAY_OFF, Set.of(LocalDate.of(2027, 3, 26)));

    assertThat(units).isEqualByComparingTo("24"); // 22 weekdays + 4 × 0.5
  }

  @Test
  void standardUnitsWithoutShiftFallBackToCompanyDaysOff() {
    BigDecimal units =
        WorkCalendarCalculator.standardUnits(
            YearMonth.of(2027, 3), date -> Optional.empty(), Set.of(6, 7), Set.of());

    assertThat(units).isEqualByComparingTo("23"); // US-22 AC1
  }

  @Test
  void rejectsOverlappingMorningAndAfternoon() {
    List<ShiftSession> sessions =
        List.of(
            new ShiftSession(1, Kind.MORNING, time("08:00"), time("12:30")),
            new ShiftSession(1, Kind.AFTERNOON, time("12:00"), time("17:00")));

    assertThatThrownBy(() -> ShiftSessionRules.validate(sessions))
        .isInstanceOf(BusinessException.class);
  }

  @Test
  void rejectsFullSessionCombinedWithHalfSession() {
    List<ShiftSession> sessions =
        List.of(
            new ShiftSession(3, Kind.FULL, time("22:00"), time("06:00")),
            new ShiftSession(3, Kind.MORNING, time("08:00"), time("12:00")));

    assertThatThrownBy(() -> ShiftSessionRules.validate(sessions))
        .isInstanceOf(BusinessException.class);
  }

  @Test
  void rejectsDuplicateKindOnSameDayAndInvalidWeekday() {
    assertThatThrownBy(() ->
            ShiftSessionRules.validate(
                List.of(
                    new ShiftSession(2, Kind.MORNING, time("08:00"), time("12:00")),
                    new ShiftSession(2, Kind.MORNING, time("08:30"), time("11:00")))))
        .isInstanceOf(BusinessException.class);
    assertThatThrownBy(() ->
            ShiftSessionRules.validate(
                List.of(new ShiftSession(8, Kind.MORNING, time("08:00"), time("12:00")))))
        .isInstanceOf(BusinessException.class);
  }

  @Test
  void rejectsOvernightHalfSession() {
    assertThatThrownBy(() ->
            ShiftSessionRules.validate(
                List.of(new ShiftSession(1, Kind.AFTERNOON, time("18:00"), time("02:00")))))
        .isInstanceOf(BusinessException.class);
  }
}
