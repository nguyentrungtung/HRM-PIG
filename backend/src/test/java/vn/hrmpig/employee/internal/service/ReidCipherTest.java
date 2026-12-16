package vn.hrmpig.employee.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import vn.hrmpig.shared.crypto.FieldCipher;
import vn.hrmpig.shared.crypto.FieldCryptoProperties;
import vn.hrmpig.shared.crypto.ReidCipher;
import vn.hrmpig.shared.crypto.ReidCryptoProperties;

/** TC-03 (TASK-073): independent APP_REID_KEY AES-256-GCM encryption, rotation and tamper check. */
class ReidCipherTest {

  private static final SecureRandom RANDOM = new SecureRandom();

  private static String randomKey() {
    byte[] key = new byte[32];
    RANDOM.nextBytes(key);
    return Base64.getEncoder().encodeToString(key);
  }

  @Test
  void encryptsWithIndependentKeySupportsKeyRotationAndRejectsTampering() {
    String fieldKey = randomKey();
    String keyV1 = randomKey();
    String keyV2 = randomKey();

    ReidCipher cipherV1 = new ReidCipher(new ReidCryptoProperties(keyV1, 1, ""));
    FieldCipher fieldCipher = new FieldCipher(new FieldCryptoProperties(fieldKey, randomKey(), 1));

    String payload = "{\"fullName\":\"Nguyễn Văn X\",\"nationalId\":\"001203004567\"}";
    byte[] sealedV1 = cipherV1.encrypt(payload);

    assertThat(sealedV1[0]).isEqualTo((byte) 1);
    assertThat(new String(sealedV1, StandardCharsets.ISO_8859_1)).doesNotContain("Nguyễn Văn X");
    assertThat(cipherV1.decrypt(sealedV1)).isEqualTo(payload);

    // Independent of APP_FIELD_ENC_KEY
    assertThatThrownBy(() -> fieldCipher.decrypt(sealedV1))
        .isInstanceOf(IllegalStateException.class);

    // Rotate active key to version 2 while keeping version 1 in APP_REID_PREVIOUS_KEYS
    ReidCipher cipherV2 = new ReidCipher(new ReidCryptoProperties(keyV2, 2, "1:" + keyV1));
    assertThat(cipherV2.activeKeyVersion()).isEqualTo(2);
    assertThat(cipherV2.decrypt(sealedV1)).isEqualTo(payload);

    byte[] sealedV2 = cipherV2.encrypt(payload);
    assertThat(sealedV2[0]).isEqualTo((byte) 2);
    assertThat(cipherV2.decrypt(sealedV2)).isEqualTo(payload);

    // Tampered tag or modified version fails GCM verification
    byte[] tampered = sealedV2.clone();
    tampered[tampered.length - 1] ^= 1;
    assertThatThrownBy(() -> cipherV2.decrypt(tampered)).isInstanceOf(IllegalStateException.class);

    byte[] wrongVersion = sealedV2.clone();
    wrongVersion[0] = 1;
    assertThatThrownBy(() -> cipherV2.decrypt(wrongVersion))
        .isInstanceOf(IllegalStateException.class);

    // Wrong key cannot decrypt
    ReidCipher otherCipher = new ReidCipher(new ReidCryptoProperties(randomKey(), 1, ""));
    assertThatThrownBy(() -> otherCipher.decrypt(sealedV1))
        .isInstanceOf(IllegalStateException.class);

    // Fail-fast on missing / invalid / non-32-byte active or previous keys
    String shortKey = Base64.getEncoder().encodeToString(new byte[16]);
    assertThatThrownBy(() -> new ReidCipher(new ReidCryptoProperties("", 1, "")))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("APP_REID_KEY");
    assertThatThrownBy(() -> new ReidCipher(new ReidCryptoProperties(shortKey, 1, "")))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("APP_REID_KEY");
    assertThatThrownBy(() -> new ReidCipher(new ReidCryptoProperties("not-base64!!", 1, "")))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("APP_REID_KEY");
    assertThatThrownBy(() -> new ReidCipher(new ReidCryptoProperties(keyV2, 2, "1:" + shortKey)))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("APP_REID_KEY");
    assertThatThrownBy(() -> new ReidCipher(new ReidCryptoProperties(keyV2, 2, "bad-entry")))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("APP_REID_KEY");
  }
}
