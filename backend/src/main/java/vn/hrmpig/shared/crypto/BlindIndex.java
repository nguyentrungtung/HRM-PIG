package vn.hrmpig.shared.crypto;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/**
 * HMAC-SHA256 "blind index" of a sensitive value (ADR-0013): equal values give equal hex strings,
 * so encrypted columns can be checked for duplicates without decrypting them. Uses its own key.
 */
@Component
public class BlindIndex {

  private static final String ALGORITHM = "HmacSHA256";

  private final SecretKey key;

  /**
   * Builds the index; fails at startup when the key is missing or not 32 bytes.
   *
   * @param properties the keys
   */
  public BlindIndex(FieldCryptoProperties properties) {
    this.key =
        new SecretKeySpec(
            FieldCryptoProperties.decode(properties.hmacKey(), "APP_FIELD_HMAC_KEY"), ALGORITHM);
  }

  /**
   * Returns the index of {@code value}.
   *
   * @param value the plain value, or {@code null}
   * @return 64 lowercase hex characters, or {@code null} for {@code null}
   */
  public String of(String value) {
    if (value == null) {
      return null;
    }
    try {
      Mac mac = Mac.getInstance(ALGORITHM);
      mac.init(key);
      return HexFormat.of().formatHex(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("Blind index failed", e);
    }
  }
}
