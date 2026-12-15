package vn.hrmpig.identity.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import org.junit.jupiter.api.Test;
import vn.hrmpig.shared.BusinessException;

/** BR-39 (TASK-023 AC2, TC-02): length 10–128 and no common password, checked offline. */
class PasswordPolicyTest {

  private final PasswordPolicy policy = new PasswordPolicy();

  @Test
  void rejectsCommonAndOutOfRange() {
    assertReason("12345678910", "COMMON");
    assertReason("12345678910".toUpperCase(), "COMMON");
    assertReason("PassWord1234", "COMMON"); // the list is compared case-insensitively
    assertReason("a".repeat(9), "TOO_SHORT");
    assertReason("a".repeat(129), "TOO_LONG");
    assertReason(null, "TOO_SHORT");

    assertThatCode(() -> policy.check("Hoa-sen-26")).doesNotThrowAnyException(); // exactly 10
    assertThatCode(() -> policy.check("Hoa-sen-2026")).doesNotThrowAnyException();
    assertThatCode(() -> policy.check("x".repeat(127) + "y")).doesNotThrowAnyException(); // 128
  }

  @Test
  void listIsLoadedFromTheBundledFile() {
    assertThat(policy.size()).isGreaterThan(9_000);
  }

  private void assertReason(String password, String reason) {
    BusinessException error =
        catchThrowableOfType(BusinessException.class, () -> policy.check(password));
    assertThat(error).as("password %s", password).isNotNull();
    assertThat(error.getErrorCode()).isEqualTo(IdentityErrorCode.WEAK_PASSWORD);
    assertThat(error.getProperties()).containsEntry("reason", reason);
  }
}
