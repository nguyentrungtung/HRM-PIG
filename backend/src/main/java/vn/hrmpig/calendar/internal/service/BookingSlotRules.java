package vn.hrmpig.calendar.internal.service;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import vn.hrmpig.shared.BusinessException;

/**
 * Time rules of a room booking (BR-33): 15-minute steps in Vietnam time, inside one day (ending at
 * midnight is fine), not started yet, and starting at most 90 days from today.
 */
final class BookingSlotRules {

  static final int STEP_MINUTES = 15;
  static final int MAX_DAYS_AHEAD = 90;

  private BookingSlotRules() {}

  /**
   * Checks a requested slot.
   *
   * @param start slot start
   * @param end slot end (exclusive)
   * @param now current instant
   * @throws BusinessException {@link CalendarErrorCode#BOOKING_INVALID_SLOT} when a rule fails
   */
  static void validate(Instant start, Instant end, Instant now) {
    if (start == null || end == null || !end.isAfter(start)) {
      throw invalid("End must be after start");
    }
    ZonedDateTime from = start.atZone(RecurrenceExpander.VN_ZONE);
    ZonedDateTime to = end.atZone(RecurrenceExpander.VN_ZONE);
    checkShape(from, to);
    checkWindow(start, from.toLocalDate(), now);
  }

  private static void checkShape(ZonedDateTime from, ZonedDateTime to) {
    if (!onStep(from) || !onStep(to)) {
      throw invalid("Times must be on " + STEP_MINUTES + "-minute steps");
    }
    if (to.isAfter(from.toLocalDate().plusDays(1).atStartOfDay(RecurrenceExpander.VN_ZONE))) {
      throw invalid("A booking must stay within one day");
    }
  }

  private static void checkWindow(Instant start, LocalDate day, Instant now) {
    if (start.isBefore(now)) {
      throw invalid("A booking cannot start in the past");
    }
    LocalDate today = now.atZone(RecurrenceExpander.VN_ZONE).toLocalDate();
    if (day.isAfter(today.plusDays(MAX_DAYS_AHEAD))) {
      throw invalid("A booking can start at most " + MAX_DAYS_AHEAD + " days ahead");
    }
  }

  /** Length of a slot. */
  static Duration length(Instant start, Instant end) {
    return Duration.between(start, end);
  }

  private static boolean onStep(ZonedDateTime time) {
    return time.getSecond() == 0 && time.getNano() == 0 && time.getMinute() % STEP_MINUTES == 0;
  }

  private static BusinessException invalid(String detail) {
    return new BusinessException(CalendarErrorCode.BOOKING_INVALID_SLOT, detail);
  }
}
