package vn.hrmpig.employee.internal.service.assignment;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

/** Transfers take effect on the Vietnam date, whatever the server clock's zone. */
class WorkDayTest {

  @Test
  void lateUtcEveningIsAlreadyTheNextDayInVietnam() {
    Clock utc = Clock.fixed(Instant.parse("2026-01-31T23:30:00Z"), ZoneOffset.UTC);

    assertThat(WorkDay.today(utc)).isEqualTo(LocalDate.of(2026, 2, 1));
  }
}
