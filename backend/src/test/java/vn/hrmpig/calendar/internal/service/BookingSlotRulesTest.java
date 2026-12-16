package vn.hrmpig.calendar.internal.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;
import vn.hrmpig.shared.BusinessException;

/** TASK-070 AC3, AC8 (BR-33): 15-minute steps, one day, not past, at most 90 days ahead. */
class BookingSlotRulesTest {

  private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");
  private static final Instant NOW = vn(2026, 12, 16, 8, 7);

  @Test
  void acceptsQuarterHourSlotLaterToday() {
    assertThatCode(
            () -> BookingSlotRules.validate(vn(2026, 12, 16, 9, 0), vn(2026, 12, 16, 10, 0), NOW))
        .doesNotThrowAnyException();
  }

  @Test
  void rejectsSlotNotOnFifteenMinuteSteps() {
    assertInvalid(vn(2026, 12, 17, 9, 10), vn(2026, 12, 17, 9, 40));
    assertInvalid(vn(2026, 12, 17, 9, 0), vn(2026, 12, 17, 9, 40));
    assertInvalid(vn(2026, 12, 17, 9, 0).plusSeconds(30), vn(2026, 12, 17, 9, 30));
  }

  @Test
  void rejectsEmptyOrReversedRange() {
    assertInvalid(vn(2026, 12, 17, 9, 0), vn(2026, 12, 17, 9, 0));
    assertInvalid(vn(2026, 12, 17, 10, 0), vn(2026, 12, 17, 9, 0));
  }

  @Test
  void rejectsSlotSpanningTwoDays() {
    assertInvalid(vn(2026, 12, 17, 23, 0), vn(2026, 12, 18, 1, 0));
  }

  @Test
  void acceptsSlotEndingAtMidnight() {
    assertThatCode(
            () -> BookingSlotRules.validate(vn(2026, 12, 17, 23, 0), vn(2026, 12, 18, 0, 0), NOW))
        .doesNotThrowAnyException();
  }

  @Test
  void rejectsSlotThatAlreadyStarted() {
    assertInvalid(vn(2026, 12, 16, 8, 0), vn(2026, 12, 16, 9, 0));
  }

  @Test
  void acceptsNinetyDaysAheadButNotNinetyOne() {
    assertThatCode(
            () -> BookingSlotRules.validate(vn(2027, 3, 16, 9, 0), vn(2027, 3, 16, 10, 0), NOW))
        .doesNotThrowAnyException();
    assertInvalid(vn(2027, 3, 17, 9, 0), vn(2027, 3, 17, 10, 0));
  }

  private static void assertInvalid(Instant start, Instant end) {
    assertThatThrownBy(() -> BookingSlotRules.validate(start, end, NOW))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).getErrorCode())
        .isEqualTo(CalendarErrorCode.BOOKING_INVALID_SLOT);
  }

  private static Instant vn(int y, int m, int d, int h, int min) {
    return LocalDateTime.of(y, m, d, h, min).atZone(VN).toInstant();
  }
}
