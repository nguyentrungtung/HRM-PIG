package vn.hrmpig.calendar.internal.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.Test;
import vn.hrmpig.calendar.internal.entity.RecurrenceRule;
import vn.hrmpig.calendar.internal.service.RecurrenceExpander.Occurrence;

/** Unit tests for {@link RecurrenceExpander} covering BVA month-end, leap year, and boundaries. */
class RecurrenceExpanderTest {

  private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");

  @Test
  void expandsWeeklyOccurrencesAcrossMarchMondays() {
    Instant start = vnInstant(2026, 3, 2, 9, 0);
    Instant end = vnInstant(2026, 3, 2, 9, 30);
    Instant winStart = vnInstant(2026, 3, 1, 0, 0);
    Instant winEnd = vnInstant(2026, 4, 1, 0, 0).minusNanos(1);

    List<Occurrence> occurrences =
        RecurrenceExpander.expand(start, end, RecurrenceRule.WEEKLY, null, winStart, winEnd);

    assertThat(occurrences)
        .extracting(o -> LocalDateTime.ofInstant(o.startAt(), VN).toLocalDate())
        .containsExactly(
            LocalDate.of(2026, 3, 2),
            LocalDate.of(2026, 3, 9),
            LocalDate.of(2026, 3, 16),
            LocalDate.of(2026, 3, 23),
            LocalDate.of(2026, 3, 30));
    assertThat(occurrences)
        .allSatisfy(
            o -> assertThat(LocalDateTime.ofInstant(o.startAt(), VN).getHour()).isEqualTo(9));
  }

  @Test
  void handlesMonthEndLeapYearAndYearBoundaryCases() {
    Instant jan31Start = vnInstant(2026, 1, 31, 10, 0);
    Instant jan31End = vnInstant(2026, 1, 31, 11, 0);
    List<Occurrence> monthly =
        RecurrenceExpander.expand(
            jan31Start,
            jan31End,
            RecurrenceRule.MONTHLY,
            LocalDate.of(2026, 4, 30),
            vnInstant(2026, 1, 1, 0, 0),
            vnInstant(2026, 6, 1, 0, 0));

    assertThat(monthly)
        .extracting(o -> LocalDateTime.ofInstant(o.startAt(), VN).toLocalDate())
        .containsExactly(
            LocalDate.of(2026, 1, 31),
            LocalDate.of(2026, 2, 28),
            LocalDate.of(2026, 3, 31),
            LocalDate.of(2026, 4, 30));

    Instant leapStart = vnInstant(2024, 2, 29, 8, 30);
    Instant leapEnd = vnInstant(2024, 2, 29, 9, 0);
    List<Occurrence> yearly =
        RecurrenceExpander.expand(
            leapStart,
            leapEnd,
            RecurrenceRule.YEARLY,
            null,
            vnInstant(2025, 1, 1, 0, 0),
            vnInstant(2028, 3, 1, 0, 0));

    assertThat(yearly)
        .extracting(o -> LocalDateTime.ofInstant(o.startAt(), VN).toLocalDate())
        .containsExactly(
            LocalDate.of(2025, 2, 28),
            LocalDate.of(2026, 2, 28),
            LocalDate.of(2027, 2, 28),
            LocalDate.of(2028, 2, 29));
  }

  @Test
  void expandsDailyWithUntilAndZeroDurationReminder() {
    Instant start = vnInstant(2026, 12, 30, 16, 0);
    List<Occurrence> daily =
        RecurrenceExpander.expand(
            start,
            start,
            RecurrenceRule.DAILY,
            LocalDate.of(2027, 1, 2),
            vnInstant(2026, 12, 28, 0, 0),
            vnInstant(2027, 1, 5, 0, 0));

    assertThat(daily)
        .extracting(o -> LocalDateTime.ofInstant(o.startAt(), VN).toLocalDate())
        .containsExactly(
            LocalDate.of(2026, 12, 30),
            LocalDate.of(2026, 12, 31),
            LocalDate.of(2027, 1, 1),
            LocalDate.of(2027, 1, 2));
  }

  @Test
  void includesNonRecurringEventOverlappingWindowBoundary() {
    Instant start = vnInstant(2026, 3, 31, 22, 0);
    Instant end = vnInstant(2026, 4, 1, 2, 0);
    List<Occurrence> single =
        RecurrenceExpander.expand(
            start,
            end,
            RecurrenceRule.NONE,
            null,
            vnInstant(2026, 4, 1, 0, 0),
            vnInstant(2026, 4, 2, 0, 0));

    assertThat(single).containsExactly(new Occurrence(start, end));
  }

  private static Instant vnInstant(int year, int month, int day, int hour, int minute) {
    return LocalDateTime.of(year, month, day, hour, minute).atZone(VN).toInstant();
  }
}
