package vn.hrmpig.workflow.internal.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.hrmpig.workflow.WorkdayCalendarPort.Half;

/** Fallback session day count without the attendance calendar (TASK-036 AC25). */
class SessionDaysTest {

  private final CalendarDayCount count = new CalendarDayCount();
  private final UUID company = UUID.randomUUID();
  private final UUID employee = UUID.randomUUID();

  private double days(String from, Half fromHalf, String to, Half toHalf) {
    return count
        .workingDays(
            company, employee, LocalDate.parse(from), fromHalf, LocalDate.parse(to), toHalf)
        .doubleValue();
  }

  @Test
  void afternoonToMorningCountsHalvesAtBothEnds() {
    assertThat(days("2026-11-10", Half.AFTERNOON, "2026-11-12", Half.MORNING)).isEqualTo(2.0);
  }

  @Test
  void singleDayHalves() {
    assertThat(days("2026-11-10", Half.MORNING, "2026-11-10", Half.MORNING)).isEqualTo(0.5);
    assertThat(days("2026-11-10", Half.AFTERNOON, "2026-11-10", Half.AFTERNOON)).isEqualTo(0.5);
    assertThat(days("2026-11-10", Half.MORNING, "2026-11-10", Half.AFTERNOON)).isEqualTo(1.0);
    assertThat(days("2026-11-10", Half.AFTERNOON, "2026-11-10", Half.MORNING)).isZero();
  }
}
