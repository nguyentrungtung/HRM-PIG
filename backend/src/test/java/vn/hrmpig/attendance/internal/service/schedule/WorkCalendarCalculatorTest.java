package vn.hrmpig.attendance.internal.service.schedule;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Unit tests for {@link WorkCalendarCalculator} (US-19 AC7, BR-15). */
class WorkCalendarCalculatorTest {

  @Test
  void computesMonthlyStandardWorkdaysWithoutDoubleCountingWeekendHoliday() {
    // April 2027: 30 days (4 Saturdays + 4 Sundays = 8 weekend days -> 22 weekdays)
    YearMonth april2027 = YearMonth.of(2027, 4);
    Set<Integer> satSun = Set.of(6, 7);
    Set<LocalDate> holidays =
        Set.of(
            LocalDate.of(2027, 4, 30), // Friday -> subtracts 1
            LocalDate.of(2027, 4, 18), // Sunday -> already a weekly day off, not subtracted twice
            LocalDate.of(2027, 5, 1) // May -> outside April, ignored
            );

    int standardDays = WorkCalendarCalculator.standardWorkdays(april2027, satSun, holidays);

    assertThat(standardDays).isEqualTo(21);
  }
}
