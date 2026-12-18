package vn.hrmpig.shared.crypto;

import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Startup fail-fast check guaranteeing cryptographic key independence between {@code
 * APP_FIELD_ENC_KEY}, {@code APP_FIELD_HMAC_KEY}, {@code APP_REID_KEY}, and any rotated {@code
 * APP_REID_PREVIOUS_KEYS} (ADR-0013, ADR-0015, SEC-18). Never logs or includes raw key values.
 */
@Component
public class CryptoKeySeparationValidator {

  /** Validates that field encryption, blind-index HMAC, and re-identification keys are distinct. */
  public CryptoKeySeparationValidator(
      FieldCryptoProperties fieldProperties, ReidCryptoProperties reidProperties) {
    byte[] fieldEnc = FieldCryptoProperties.decode(fieldProperties.encKey(), "APP_FIELD_ENC_KEY");
    byte[] fieldHmac =
        FieldCryptoProperties.decode(fieldProperties.hmacKey(), "APP_FIELD_HMAC_KEY");
    byte[] reidActive = FieldCryptoProperties.decode(reidProperties.key(), "APP_REID_KEY");

    requireDistinct(fieldEnc, fieldHmac, "APP_FIELD_ENC_KEY", "APP_FIELD_HMAC_KEY");
    requireDistinct(reidActive, fieldEnc, "APP_REID_KEY", "APP_FIELD_ENC_KEY");
    requireDistinct(reidActive, fieldHmac, "APP_REID_KEY", "APP_FIELD_HMAC_KEY");

    List<NamedKey> previousKeys = parsePreviousKeys(reidProperties.previousKeys());
    for (int i = 0; i < previousKeys.size(); i++) {
      NamedKey prev = previousKeys.get(i);
      requireDistinct(prev.bytes(), fieldEnc, prev.label(), "APP_FIELD_ENC_KEY");
      requireDistinct(prev.bytes(), fieldHmac, prev.label(), "APP_FIELD_HMAC_KEY");
      requireDistinct(prev.bytes(), reidActive, prev.label(), "APP_REID_KEY");
      for (int j = 0; j < i; j++) {
        NamedKey earlier = previousKeys.get(j);
        requireDistinct(prev.bytes(), earlier.bytes(), prev.label(), earlier.label());
      }
    }
  }

  private static void requireDistinct(
      byte[] left, byte[] right, String leftName, String rightName) {
    if (MessageDigest.isEqual(left, right)) {
      throw new IllegalStateException(
          leftName + " must be an independent key distinct from " + rightName);
    }
  }

  private static List<NamedKey> parsePreviousKeys(String previousKeys) {
    if (previousKeys == null || previousKeys.isBlank()) {
      return List.of();
    }
    List<NamedKey> out = new ArrayList<>();
    for (String rawEntry : previousKeys.split(",")) {
      String entry = rawEntry.trim();
      if (entry.isEmpty()) {
        continue;
      }
      int colon = entry.indexOf(':');
      if (colon <= 0 || colon == entry.length() - 1) {
        throw new IllegalStateException("APP_REID_PREVIOUS_KEYS entry must be version:base64");
      }
      int version = parseVersion(entry.substring(0, colon).trim());
      String label = "APP_REID_PREVIOUS_KEYS(v" + version + ")";
      byte[] bytes = FieldCryptoProperties.decode(entry.substring(colon + 1).trim(), label);
      out.add(new NamedKey(label, bytes));
    }
    return out;
  }

  private static int parseVersion(String rawVersion) {
    final int version;
    try {
      version = Integer.parseInt(rawVersion);
    } catch (NumberFormatException ex) {
      throw new IllegalStateException("APP_REID_PREVIOUS_KEYS version must be an integer 1..127");
    }
    if (version < 1 || version > 127) {
      throw new IllegalStateException("APP_REID_PREVIOUS_KEYS version must be between 1 and 127");
    }
    return version;
  }

  private record NamedKey(String label, byte[] bytes) {}
}
