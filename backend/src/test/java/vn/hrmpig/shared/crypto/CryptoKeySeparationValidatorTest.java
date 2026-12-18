package vn.hrmpig.shared.crypto;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.security.SecureRandom;
import java.util.Base64;
import org.junit.jupiter.api.Test;

/**
 * TC-06 (TASK-079, SEC-18): startup rejection of duplicate crypto keys without leaking key data.
 */
class CryptoKeySeparationValidatorTest {

  private static final SecureRandom RANDOM = new SecureRandom();

  private static String randomKey() {
    byte[] bytes = new byte[32];
    RANDOM.nextBytes(bytes);
    return Base64.getEncoder().encodeToString(bytes);
  }

  @Test
  void rejectsDuplicateCryptoKeysAndAcceptsIndependentKeys() {
    String enc = randomKey();
    String hmac = randomKey();
    String reid = randomKey();
    String prev = randomKey();

    assertThatCode(() ->
            new CryptoKeySeparationValidator(
                new FieldCryptoProperties(enc, hmac, 1),
                new ReidCryptoProperties(reid, 2, "1:" + prev)))
        .doesNotThrowAnyException();

    assertThatCode(() ->
            new CryptoKeySeparationValidator(
                new FieldCryptoProperties(enc, hmac, 1), new ReidCryptoProperties(reid, 1, null)))
        .doesNotThrowAnyException();

    assertThatCode(() ->
            new CryptoKeySeparationValidator(
                new FieldCryptoProperties(enc, hmac, 1),
                new ReidCryptoProperties(reid, 1, "  ,  ")))
        .doesNotThrowAnyException();

    assertThatThrownBy(() ->
            new CryptoKeySeparationValidator(
                new FieldCryptoProperties(enc, enc, 1), new ReidCryptoProperties(reid, 1, "")))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("APP_FIELD_ENC_KEY")
        .hasMessageContaining("APP_FIELD_HMAC_KEY")
        .hasMessageNotContaining(enc);

    assertThatThrownBy(() ->
            new CryptoKeySeparationValidator(
                new FieldCryptoProperties(enc, hmac, 1), new ReidCryptoProperties(enc, 1, "")))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("APP_REID_KEY")
        .hasMessageContaining("APP_FIELD_ENC_KEY")
        .hasMessageNotContaining(enc);

    assertThatThrownBy(() ->
            new CryptoKeySeparationValidator(
                new FieldCryptoProperties(enc, hmac, 1), new ReidCryptoProperties(hmac, 1, "")))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("APP_REID_KEY")
        .hasMessageContaining("APP_FIELD_HMAC_KEY")
        .hasMessageNotContaining(hmac);

    assertThatThrownBy(() ->
            new CryptoKeySeparationValidator(
                new FieldCryptoProperties(enc, hmac, 1),
                new ReidCryptoProperties(reid, 2, "1:" + enc)))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("APP_REID_PREVIOUS_KEYS(v1)")
        .hasMessageContaining("APP_FIELD_ENC_KEY")
        .hasMessageNotContaining(enc);

    assertThatThrownBy(() ->
            new CryptoKeySeparationValidator(
                new FieldCryptoProperties(enc, hmac, 1),
                new ReidCryptoProperties(reid, 2, "1:" + hmac)))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("APP_REID_PREVIOUS_KEYS(v1)")
        .hasMessageContaining("APP_FIELD_HMAC_KEY")
        .hasMessageNotContaining(hmac);

    assertThatThrownBy(() ->
            new CryptoKeySeparationValidator(
                new FieldCryptoProperties(enc, hmac, 1),
                new ReidCryptoProperties(reid, 2, "1:" + reid)))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("APP_REID_PREVIOUS_KEYS(v1)")
        .hasMessageContaining("APP_REID_KEY")
        .hasMessageNotContaining(reid);

    assertThatThrownBy(() ->
            new CryptoKeySeparationValidator(
                new FieldCryptoProperties(enc, hmac, 1),
                new ReidCryptoProperties(reid, 3, "1:" + prev + ",2:" + prev)))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("APP_REID_PREVIOUS_KEYS(v2)")
        .hasMessageContaining("APP_REID_PREVIOUS_KEYS(v1)")
        .hasMessageNotContaining(prev);

    assertThatThrownBy(() ->
            new CryptoKeySeparationValidator(
                new FieldCryptoProperties(enc, hmac, 1),
                new ReidCryptoProperties(reid, 2, prev + ":1")))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("APP_REID_PREVIOUS_KEYS")
        .hasMessageNotContaining(prev);
  }
}
