package vn.hrmpig.calendar.internal.service;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import vn.hrmpig.calendar.internal.entity.RecurrenceRule;

/**
 * Pure calendar recurrence calculator in {@code Asia/Ho_Chi_Minh} (BR-36). Expands single or
 * recurring events within a bounded query window {@code [windowStart, windowEnd]}.
 */
final class RecurrenceExpander {

  static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
  private static final int MAX_STEPS = 4000;

  private RecurrenceExpander() {}

  /** One expanded occurrence of an event. */
  record Occurrence(Instant startAt, Instant endAt) {}

  /** Expands occurrences whose interval overlaps {@code [windowStart, windowEnd]} (inclusive). */
  static List<Occurrence> expand(
      Instant baseStartAt,
      Instant baseEndAt,
      RecurrenceRule rule,
      LocalDate recurrenceUntil,
      Instant windowStart,
      Instant windowEnd) {
    if (windowEnd.isBefore(windowStart) || baseEndAt.isBefore(baseStartAt)) {
      return List.of();
    }
    if (rule == null || rule == RecurrenceRule.NONE) {
      return overlaps(baseStartAt, baseEndAt, windowStart, windowEnd)
          ? List.of(new Occurrence(baseStartAt, baseEndAt))
          : List.of();
    }
    return expandRecurring(baseStartAt, baseEndAt, rule, recurrenceUntil, windowStart, windowEnd);
  }

  private static List<Occurrence> expandRecurring(
      Instant baseStartAt,
      Instant baseEndAt,
      RecurrenceRule rule,
      LocalDate recurrenceUntil,
      Instant windowStart,
      Instant windowEnd) {
    Duration duration = Duration.between(baseStartAt, baseEndAt);
    ZonedDateTime baseZdt = ZonedDateTime.ofInstant(baseStartAt, VN_ZONE);
    long step = initialStep(baseZdt, duration, rule, windowStart);
    List<Occurrence> out = new ArrayList<>();
    for (int emitted = 0; emitted < MAX_STEPS; step++, emitted++) {
      ZonedDateTime occZdt = advance(baseZdt, rule, step);
      LocalDate occDate = occZdt.toLocalDate();
      if (recurrenceUntil != null && occDate.isAfter(recurrenceUntil)) {
        break;
      }
      Instant occStart = occZdt.toInstant();
      if (occStart.isAfter(windowEnd)) {
        break;
      }
      Instant occEnd = occStart.plus(duration);
      if (overlaps(occStart, occEnd, windowStart, windowEnd)) {
        out.add(new Occurrence(occStart, occEnd));
      }
    }
    return List.copyOf(out);
  }

  private static long initialStep(
      ZonedDateTime baseZdt, Duration duration, RecurrenceRule rule, Instant windowStart) {
    Instant searchFrom = windowStart.minus(duration);
    if (!baseZdt.toInstant().isBefore(searchFrom)) {
      return 0;
    }
    ZonedDateTime target = ZonedDateTime.ofInstant(searchFrom, VN_ZONE);
    long diff =
        switch (rule) {
          case DAILY -> ChronoUnit.DAYS.between(baseZdt.toLocalDate(), target.toLocalDate());
          case WEEKLY -> ChronoUnit.WEEKS.between(baseZdt.toLocalDate(), target.toLocalDate());
          case MONTHLY ->
              ChronoUnit.MONTHS.between(
                  baseZdt.toLocalDate().withDayOfMonth(1), target.toLocalDate().withDayOfMonth(1));
          case YEARLY -> (long) target.getYear() - baseZdt.getYear();
          case NONE -> 0L;
        };
    return Math.max(0L, diff - 2L);
  }

  private static ZonedDateTime advance(ZonedDateTime baseZdt, RecurrenceRule rule, long step) {
    return switch (rule) {
      case DAILY -> baseZdt.plusDays(step);
      case WEEKLY -> baseZdt.plusWeeks(step);
      case MONTHLY -> baseZdt.plusMonths(step);
      case YEARLY -> baseZdt.plusYears(step);
      case NONE -> baseZdt;
    };
  }

  private static boolean overlaps(
      Instant start, Instant end, Instant windowStart, Instant windowEnd) {
    return !end.isBefore(windowStart) && !start.isAfter(windowEnd);
  }
}
