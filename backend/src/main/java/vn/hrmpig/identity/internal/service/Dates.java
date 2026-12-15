package vn.hrmpig.identity.internal.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;

/** Days as people in Vietnam count them: a last working day ends at midnight Vietnam time. */
final class Dates {

  static final String ZONE = "Asia/Ho_Chi_Minh";
  private static final ZoneId VN_ZONE = ZoneId.of(ZONE);

  private Dates() {}

  static LocalDate today(Clock clock) {
    return LocalDate.now(clock.withZone(VN_ZONE));
  }
}
