package vn.hrmpig.shared.crypto;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.HashMap;
import java.util.Map;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/**
 * Encrypts {@code emp_reidentification} payloads with AES-256-GCM using an independent key ({@code
 * APP_REID_KEY}, ADR-0015, SEC-18). Supports decrypting older key versions via {@code
 * APP_REID_PREVIOUS_KEYS}.
 */
@Component
public class ReidCipher {

  private static final String TRANSFORMATION = "AES/GCM/NoPadding";
  private static final int IV_BYTES = 12;
  private static final int TAG_BITS = 128;
  private static final int HEADER = 1 + IV_BYTES;
  private static final int MAX_VERSION = 127;

  private final SecretKey activeKey;
  private final byte activeVersion;
  private final Map<Byte, SecretKey> keysByVersion;
  private final SecureRandom random = new SecureRandom();

  /**
   * Builds the cipher; fails fast at startup if the active key or any previous key is missing or
   * not 32 bytes.
   *
   * @param properties re-identification key settings
   */
  public ReidCipher(ReidCryptoProperties properties) {
    if (properties.keyVersion() < 1 || properties.keyVersion() > MAX_VERSION) {
      throw new IllegalStateException("APP_REID_KEY_VERSION must be 1 to 127");
    }
    this.activeVersion = (byte) properties.keyVersion();
    this.activeKey =
        new SecretKeySpec(FieldCryptoProperties.decode(properties.key(), "APP_REID_KEY"), "AES");
    Map<Byte, SecretKey> map = new HashMap<>();
    map.put(activeVersion, activeKey);
    parsePreviousKeys(properties.previousKeys(), properties.keyVersion(), map);
    this.keysByVersion = Map.copyOf(map);
  }

  /** Version number used when encrypting new records. */
  public int activeKeyVersion() {
    return activeVersion;
  }

  /**
   * Encrypts {@code plain} with the active key.
   *
   * @param plain JSON payload, or {@code null}
   * @return ciphertext prefixed with key version and IV, or {@code null}
   */
  public byte[] encrypt(String plain) {
    if (plain == null) {
      return null;
    }
    byte[] iv = new byte[IV_BYTES];
    random.nextBytes(iv);
    try {
      Cipher cipher = Cipher.getInstance(TRANSFORMATION);
      cipher.init(Cipher.ENCRYPT_MODE, activeKey, new GCMParameterSpec(TAG_BITS, iv));
      cipher.updateAAD(new byte[] {activeVersion});
      byte[] sealed = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
      return ByteBuffer.allocate(HEADER + sealed.length)
          .put(activeVersion)
          .put(iv)
          .put(sealed)
          .array();
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("Re-identification encryption failed", e);
    }
  }

  /**
   * Decrypts a payload produced by {@link #encrypt}, selecting the key by the stored version byte.
   *
   * @param stored ciphertext bytes, or {@code null}
   * @return decrypted JSON payload, or {@code null}
   * @throws IllegalStateException when tampered or using an unknown key version
   */
  public String decrypt(byte[] stored) {
    if (stored == null) {
      return null;
    }
    if (stored.length <= HEADER) {
      throw new IllegalStateException("Damaged encrypted re-identification payload");
    }
    byte version = stored[0];
    SecretKey key = keysByVersion.get(version);
    if (key == null) {
      throw new IllegalStateException("Unknown APP_REID_KEY version: " + version);
    }
    try {
      Cipher cipher = Cipher.getInstance(TRANSFORMATION);
      cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, stored, 1, IV_BYTES));
      cipher.updateAAD(stored, 0, 1);
      byte[] plain = cipher.doFinal(stored, HEADER, stored.length - HEADER);
      return new String(plain, StandardCharsets.UTF_8);
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("Re-identification payload failed verification", e);
    }
  }

  private static void parsePreviousKeys(
      String previousKeys, int activeVersion, Map<Byte, SecretKey> map) {
    if (previousKeys == null || previousKeys.isBlank()) {
      return;
    }
    for (String rawEntry : previousKeys.split(",")) {
      String entry = rawEntry.trim();
      if (!entry.isEmpty()) {
        addPreviousKey(entry, activeVersion, map);
      }
    }
  }

  private static void addPreviousKey(String entry, int activeVersion, Map<Byte, SecretKey> map) {
    int colon = entry.indexOf(':');
    if (colon <= 0 || colon == entry.length() - 1) {
      throw new IllegalStateException(
          "APP_REID_KEY / APP_REID_PREVIOUS_KEYS entry must be version:base64");
    }
    int version = parseVersion(entry.substring(0, colon).trim(), activeVersion);
    byte versionByte = (byte) version;
    if (map.containsKey(versionByte)) {
      throw new IllegalStateException(
          "Duplicate key version in APP_REID_KEY / APP_REID_PREVIOUS_KEYS: " + version);
    }
    byte[] keyBytes =
        FieldCryptoProperties.decode(
            entry.substring(colon + 1).trim(), "APP_REID_KEY (previous v" + version + ")");
    map.put(versionByte, new SecretKeySpec(keyBytes, "AES"));
  }

  private static int parseVersion(String rawVersion, int activeVersion) {
    final int version;
    try {
      version = Integer.parseInt(rawVersion);
    } catch (NumberFormatException e) {
      throw new IllegalStateException(
          "APP_REID_KEY / APP_REID_PREVIOUS_KEYS version must be an integer", e);
    }
    if (version < 1 || version > MAX_VERSION || version == activeVersion) {
      throw new IllegalStateException(
          "Invalid previous version in APP_REID_KEY / APP_REID_PREVIOUS_KEYS: " + version);
    }
    return version;
  }
}
