package vn.hrmpig.attendance.internal.service.schedule;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import vn.hrmpig.attendance.ShiftSpec;
import vn.hrmpig.workflow.WorkdayCalendarPort.Half;

/** Leave days counted by the sessions of the shift in force (TASK-036 AC25, AC23). */
class SessionWorkdaysTest {

  private static final Set<Integer> SUNDAY_OFF = Set.of(7);

  private double days(String from, Half fromHalf, String to, Half toHalf, Set<LocalDate> holidays) {
    ShiftSpec office = ShiftSessionsTest.office();
    return SessionWorkdays.count(
            LocalDate.parse(from),
            fromHalf,
            LocalDate.parse(to),
            toHalf,
            date -> Optional.of(office),
            SUNDAY_OFF,
            holidays)
        .doubleValue();
  }

  @Test
  void tuesdayAfternoonToThursdayMorningIsTwoDays() {
    assertThat(days("2026-11-10", Half.AFTERNOON, "2026-11-12", Half.MORNING, Set.of()))
        .isEqualTo(2.0);
  }

  @Test
  void weekendFollowsTheShiftSessions() {
    // Fri 13/11 afternoon 0.5 + Sat morning 0.5 + Sunday 0 + Mon 16/11 morning 0.5
    assertThat(days("2026-11-13", Half.AFTERNOON, "2026-11-16", Half.MORNING, Set.of()))
        .isEqualTo(1.5);
    // Saturday afternoon is not worked by the office shift
    assertThat(days("2026-11-14", Half.AFTERNOON, "2026-11-14", Half.AFTERNOON, Set.of())).isZero();
  }

  @Test
  void holidaysAreNotCounted() {
    assertThat(
            days(
                "2026-11-10",
                Half.MORNING,
                "2026-11-12",
                Half.AFTERNOON,
                Set.of(LocalDate.of(2026, 11, 11))))
        .isEqualTo(2.0);
  }
}
