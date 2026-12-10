package vn.hrmpig.shared.crypto;

import java.util.Base64;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Keys for field-level encryption (ADR-0013), bound from {@code app.crypto.field}. Both keys are
 * base64 of 32 random bytes and come from the environment; they are never logged.
 *
 * @param encKey AES-256 key ({@code APP_FIELD_ENC_KEY})
 * @param hmacKey HMAC-SHA256 key of the blind index ({@code APP_FIELD_HMAC_KEY})
 * @param keyVersion version written in front of every ciphertext (1 to 127)
 */
@ConfigurationProperties("app.crypto.field")
public record FieldCryptoProperties(String encKey, String hmacKey, int keyVersion) {

  private static final int KEY_BYTES = 32;

  @Override
  public String toString() {
    return "FieldCryptoProperties[keyVersion=" + keyVersion + "]";
  }

  /** Decodes {@code base64} as a 32-byte key; fails naming {@code envName} when it is not one. */
  static byte[] decode(String base64, String envName) {
    if (base64 == null || base64.isBlank()) {
      throw new IllegalStateException(envName + " is not set (base64 of 32 random bytes)");
    }
    final byte[] key;
    try {
      key = Base64.getDecoder().decode(base64.trim());
    } catch (IllegalArgumentException e) {
      throw new IllegalStateException(envName + " is not valid base64", e);
    }
    if (key.length != KEY_BYTES) {
      throw new IllegalStateException(envName + " must decode to 32 bytes");
    }
    return key;
  }
}
