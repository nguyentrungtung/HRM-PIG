package vn.hrmpig.calendar.internal.service;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Finds free slots of the requested length on the requested day (FR-50): 15-minute steps inside the
 * 07:00–20:00 working window in Vietnam time, never in the past, nearest to the requested start
 * first (a later slot wins a tie).
 */
final class FreeSlotFinder {

  static final LocalTime WINDOW_START = LocalTime.of(7, 0);
  static final LocalTime WINDOW_END = LocalTime.of(20, 0);

  private FreeSlotFinder() {}

  /** A half-open time range {@code [startAt, endAt)}. */
  record Slot(Instant startAt, Instant endAt) {

    boolean overlaps(Slot other) {
      return startAt.isBefore(other.endAt) && other.startAt.isBefore(endAt);
    }
  }

  /**
   * Suggests free slots.
   *
   * @param requestedStart the start the caller asked for
   * @param requestedEnd the end the caller asked for
   * @param busy live bookings of the room that day
   * @param now current instant
   * @param limit how many slots to return at most
   * @return free slots, nearest first
   */
  static List<Slot> suggest(
      Instant requestedStart, Instant requestedEnd, List<Slot> busy, Instant now, int limit) {
    Duration length = Duration.between(requestedStart, requestedEnd);
    LocalDate day = requestedStart.atZone(RecurrenceExpander.VN_ZONE).toLocalDate();
    Instant windowEnd = day.atTime(WINDOW_END).atZone(RecurrenceExpander.VN_ZONE).toInstant();
    List<Slot> free = new ArrayList<>();
    for (Instant start = day.atTime(WINDOW_START).atZone(RecurrenceExpander.VN_ZONE).toInstant();
        !start.plus(length).isAfter(windowEnd);
        start = start.plus(Duration.ofMinutes(BookingSlotRules.STEP_MINUTES))) {
      Slot candidate = new Slot(start, start.plus(length));
      if (!start.isBefore(now) && busy.stream().noneMatch(candidate::overlaps)) {
        free.add(candidate);
      }
    }
    free.sort(
        Comparator.<Slot>comparingLong(
                s -> Math.abs(Duration.between(requestedStart, s.startAt()).toMinutes()))
            .thenComparing(Slot::startAt, Comparator.reverseOrder()));
    return free.stream().limit(limit).toList();
  }
}
