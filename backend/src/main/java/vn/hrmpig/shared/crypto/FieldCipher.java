package vn.hrmpig.shared.crypto;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/**
 * Encrypts sensitive fields with AES-256-GCM (ADR-0013, BR-03). A value is stored as {@code
 * key_version (1 byte) ‖ IV (12 bytes) ‖ ciphertext + tag (16 bytes)}; the version byte is
 * authenticated too, so any change to the stored bytes makes decryption fail.
 */
@Component
public class FieldCipher {

  private static final String TRANSFORMATION = "AES/GCM/NoPadding";
  private static final int IV_BYTES = 12;
  private static final int TAG_BITS = 128;
  private static final int HEADER = 1 + IV_BYTES;
  private static final int MAX_VERSION = 127;

  private final SecretKey key;
  private final byte version;
  private final SecureRandom random = new SecureRandom();

  /**
   * Builds the cipher; fails at startup when the key is missing or not 32 bytes.
   *
   * @param properties the keys
   */
  public FieldCipher(FieldCryptoProperties properties) {
    this.key =
        new SecretKeySpec(
            FieldCryptoProperties.decode(properties.encKey(), "APP_FIELD_ENC_KEY"), "AES");
    if (properties.keyVersion() < 1 || properties.keyVersion() > MAX_VERSION) {
      throw new IllegalStateException("app.crypto.field.key-version must be 1 to 127");
    }
    this.version = (byte) properties.keyVersion();
  }

  /**
   * Encrypts {@code plain}.
   *
   * @param plain the value, or {@code null}
   * @return the stored form, or {@code null} for {@code null}
   */
  public byte[] encrypt(String plain) {
    if (plain == null) {
      return null;
    }
    byte[] iv = new byte[IV_BYTES];
    random.nextBytes(iv);
    try {
      Cipher cipher = Cipher.getInstance(TRANSFORMATION);
      cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
      cipher.updateAAD(new byte[] {version});
      byte[] sealed = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
      return ByteBuffer.allocate(HEADER + sealed.length).put(version).put(iv).put(sealed).array();
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("Field encryption failed", e);
    }
  }

  /**
   * Decrypts a value made by {@link #encrypt}.
   *
   * @param stored the stored form, or {@code null}
   * @return the plain value, or {@code null} for {@code null}
   * @throws IllegalStateException when the bytes were changed or use an unknown key version
   */
  public String decrypt(byte[] stored) {
    if (stored == null) {
      return null;
    }
    if (stored.length <= HEADER || stored[0] != version) {
      throw new IllegalStateException("Unknown key version or damaged encrypted field");
    }
    try {
      Cipher cipher = Cipher.getInstance(TRANSFORMATION);
      cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, stored, 1, IV_BYTES));
      cipher.updateAAD(stored, 0, 1);
      byte[] plain = cipher.doFinal(stored, HEADER, stored.length - HEADER);
      return new String(plain, StandardCharsets.UTF_8);
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("Encrypted field failed verification", e);
    }
  }
}
