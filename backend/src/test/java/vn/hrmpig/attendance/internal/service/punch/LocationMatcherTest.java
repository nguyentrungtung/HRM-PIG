package vn.hrmpig.attendance.internal.service.punch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;
import vn.hrmpig.shared.BusinessException;

/** Unit tests for IP CIDR and GPS Haversine matching (US-20, BR-18). */
class LocationMatcherTest {

  @Test
  void matchesIpv4AndIpv6CidrsAndSingleIp() {
    LocationSpec spec =
        new LocationSpec(List.of("10.10.0.0/24", "203.113.152.10", "::1/128"), null, null, null);

    assertThat(LocationMatcher.matches(spec, "10.10.0.42", null, null)).isTrue();
    assertThat(LocationMatcher.matches(spec, "203.113.152.10", null, null)).isTrue();
    assertThat(LocationMatcher.matches(spec, "0:0:0:0:0:0:0:1", null, null)).isTrue();
    assertThat(LocationMatcher.matches(spec, "10.10.1.5", null, null)).isFalse();
  }

  @Test
  void matchesGpsWithinRadius() {
    // Hanoi office ~ (21.028511, 105.804817), radius 150m
    LocationSpec spec = new LocationSpec(List.of(), 21.028511, 105.804817, 150);

    // ~55m away
    assertThat(LocationMatcher.matches(spec, "1.2.3.4", 21.028900, 105.805100)).isTrue();
    // ~1.5km away
    assertThat(LocationMatcher.matches(spec, "1.2.3.4", 21.042000, 105.804817)).isFalse();
    // missing GPS when IP not matched
    assertThat(LocationMatcher.matches(spec, "1.2.3.4", null, null)).isFalse();
  }

  @Test
  void rejectsInvalidCidrAndOutOfRangeRadius() {
    assertThatThrownBy(() -> LocationMatcher.validate(List.of("not-an-ip"), null, null, null))
        .isInstanceOf(BusinessException.class);
    assertThatThrownBy(() -> LocationMatcher.validate(List.of(), 21.0, 105.8, 5))
        .isInstanceOf(BusinessException.class);
    assertThatThrownBy(() -> LocationMatcher.validate(List.of(), 21.0, 105.8, 10001))
        .isInstanceOf(BusinessException.class);
    assertThatThrownBy(() -> LocationMatcher.validate(List.of(), 21.0, null, 100))
        .isInstanceOf(BusinessException.class);
  }
}
