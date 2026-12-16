package vn.hrmpig.calendar.internal.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/** Unit tests for {@link BirthdayMatcher} leap-day and year-boundary behavior. */
class BirthdayMatcherTest {

  @Test
  void matchesLeapDayAndYearBoundaryRanges() {
    assertThat(
            BirthdayMatcher.matchingDates(
                2, 29, LocalDate.of(2025, 2, 1), LocalDate.of(2025, 3, 1)))
        .containsExactly(LocalDate.of(2025, 2, 28));
    assertThat(
            BirthdayMatcher.matchingDates(
                2, 29, LocalDate.of(2024, 2, 1), LocalDate.of(2024, 3, 1)))
        .containsExactly(LocalDate.of(2024, 2, 29));
    assertThat(
            BirthdayMatcher.matchingDates(
                1, 1, LocalDate.of(2026, 12, 28), LocalDate.of(2027, 1, 3)))
        .containsExactly(LocalDate.of(2027, 1, 1));
  }
}
