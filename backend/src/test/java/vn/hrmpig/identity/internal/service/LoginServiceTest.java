package vn.hrmpig.identity.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import vn.hrmpig.identity.internal.entity.Account;
import vn.hrmpig.identity.internal.entity.AccountStatus;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;

/** Lockout rules of AC3 / Q4 (TC-08): 5 consecutive failures lock the account for 15 minutes. */
class LoginServiceTest {

  private static final String EMAIL = "admin@example.com";
  private static final String PASSWORD =
      "correct-horse-battery"; // test-only fixture, kit:allow-secret

  private final MutableClock clock = new MutableClock(Instant.parse("2026-12-09T08:00:00Z"));
  private final AccountRepository repository = mock(AccountRepository.class);
  private Account account;
  private LoginService service;

  @BeforeEach
  void setUp() {
    PasswordEncoder encoder = new PrefixEncoder();
    account = new Account(EMAIL, encoder.encode(PASSWORD), AccountStatus.ACTIVE);
    when(repository.findForLogin(anyString())).thenReturn(Optional.empty());
    when(repository.findForLogin(EMAIL)).thenReturn(Optional.of(account));
    OrganizationFacade organization = mock(OrganizationFacade.class);
    when(organization.groupId()).thenReturn(java.util.UUID.randomUUID());
    service = new LoginService(repository, encoder, clock, organization);
  }

  @Test
  void locksAtFifthFailureAndUnlocksAfterFifteenMinutes() {
    failTimes(4);
    assertThat(service.login(EMAIL, PASSWORD).email()).isEqualTo(EMAIL);
    assertThat(account.getFailedAttempts()).isZero();

    failTimes(5);
    assertError(PASSWORD, IdentityErrorCode.ACCOUNT_LOCKED);

    clock.advance(Duration.ofMinutes(15).minusSeconds(1));
    assertError(PASSWORD, IdentityErrorCode.ACCOUNT_LOCKED);

    clock.advance(Duration.ofSeconds(1));
    assertThat(service.login(EMAIL, PASSWORD).email()).isEqualTo(EMAIL);
    assertThat(account.getFailedAttempts()).isZero();
  }

  @Test
  void expiredLockStartsCountingFromZero() {
    failTimes(5);
    clock.advance(Duration.ofMinutes(15));
    failTimes(4);
    assertThat(service.login(EMAIL, PASSWORD).email()).isEqualTo(EMAIL);
  }

  @Test
  void unknownEmailAndInactiveAccountGiveTheGenericError() {
    assertThatThrownBy(() -> service.login("nobody@example.com", PASSWORD))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).getErrorCode())
        .isEqualTo(IdentityErrorCode.BAD_CREDENTIALS);

    Account pending = new Account("new@example.com", "x" + PASSWORD, AccountStatus.PENDING);
    when(repository.findForLogin("new@example.com")).thenReturn(Optional.of(pending));
    assertThatThrownBy(() -> service.login("new@example.com", PASSWORD))
        .extracting(e -> ((BusinessException) e).getErrorCode())
        .isEqualTo(IdentityErrorCode.BAD_CREDENTIALS);
  }

  private void failTimes(int times) {
    for (int i = 0; i < times; i++) {
      assertError("wrong-password", IdentityErrorCode.BAD_CREDENTIALS);
    }
  }

  private void assertError(String password, IdentityErrorCode expected) {
    assertThatThrownBy(() -> service.login(EMAIL, password))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).getErrorCode())
        .isEqualTo(expected);
  }

  /** Cheap stand-in for Argon2 so the rules, not the hashing cost, are under test. */
  private static final class PrefixEncoder implements PasswordEncoder {
    @Override
    public String encode(CharSequence raw) {
      return "x" + raw;
    }

    @Override
    public boolean matches(CharSequence raw, String encoded) {
      return encoded.equals("x" + raw);
    }
  }

  private static final class MutableClock extends Clock {
    private Instant now;

    MutableClock(Instant start) {
      this.now = start;
    }

    void advance(Duration duration) {
      now = now.plus(duration);
    }

    @Override
    public ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
      return this;
    }

    @Override
    public Instant instant() {
      return now;
    }
  }
}
