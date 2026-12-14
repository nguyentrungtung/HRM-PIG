package vn.hrmpig.employee.internal.service.assignment;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;

/** Business days run on Vietnam time (SOLUTION.md): "today" of transfers and their job. */
final class WorkDay {

  static final String ZONE = "Asia/Ho_Chi_Minh";
  private static final ZoneId VN_ZONE = ZoneId.of(ZONE);

  private WorkDay() {}

  static LocalDate today(Clock clock) {
    return LocalDate.now(clock.withZone(VN_ZONE));
  }
}
