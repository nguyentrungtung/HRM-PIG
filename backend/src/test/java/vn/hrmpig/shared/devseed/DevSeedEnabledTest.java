package vn.hrmpig.shared.devseed;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

/** The demo seeding needs the flag and a dev runtime (TASK-050 AC4, review: second guard). */
class DevSeedEnabledTest {

  private static final String FLAG = "app.seed.demo";
  private static final String SECURE_COOKIE = "server.servlet.session.cookie.secure";

  @Test
  void enabledWithFlagInDevRuntime() {
    assertThat(DevSeedEnabled.enabled(env("true", "false"))).isTrue();
  }

  @Test
  void disabledWithoutFlag() {
    assertThat(DevSeedEnabled.enabled(env(null, "false"))).isFalse();
    assertThat(DevSeedEnabled.enabled(env("false", "false"))).isFalse();
  }

  @Test
  void refusedWhereCookiesAreSecure() {
    assertThat(DevSeedEnabled.enabled(env("true", "true"))).isFalse();
    assertThat(DevSeedEnabled.enabled(env("true", null))).isFalse();
  }

  private static MockEnvironment env(String flag, String secureCookie) {
    MockEnvironment environment = new MockEnvironment();
    if (flag != null) {
      environment.setProperty(FLAG, flag);
    }
    if (secureCookie != null) {
      environment.setProperty(SECURE_COOKIE, secureCookie);
    }
    return environment;
  }
}
