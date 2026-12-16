package vn.hrmpig.shared.crypto;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Keys for encrypting {@code emp_reidentification} (ADR-0015, SEC-18), bound from {@code
 * app.crypto.reid}. Independent of {@code APP_FIELD_ENC_KEY}; never logged.
 *
 * @param key active AES-256 key ({@code APP_REID_KEY}), base64 of 32 random bytes
 * @param keyVersion version written in front of new ciphertexts (1 to 127)
 * @param previousKeys optional comma-separated {@code version:base64} keys for decrypting rotated
 *     records ({@code APP_REID_PREVIOUS_KEYS})
 */
@ConfigurationProperties("app.crypto.reid")
public record ReidCryptoProperties(String key, int keyVersion, String previousKeys) {

  @Override
  public String toString() {
    return "ReidCryptoProperties[keyVersion=" + keyVersion + "]";
  }
}
