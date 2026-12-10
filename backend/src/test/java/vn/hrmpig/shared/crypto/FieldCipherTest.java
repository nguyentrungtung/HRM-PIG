package vn.hrmpig.shared.crypto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import org.junit.jupiter.api.Test;

/** TC-14 (TASK-017): AES-256-GCM round trip, tamper detection and the HMAC blind index. */
class FieldCipherTest {

  private static final SecureRandom RANDOM = new SecureRandom();

  static String randomKey() {
    byte[] key = new byte[32];
    RANDOM.nextBytes(key);
    return Base64.getEncoder().encodeToString(key);
  }

  private static FieldCryptoProperties keys() {
    return new FieldCryptoProperties(randomKey(), randomKey(), 1);
  }

  @Test
  void roundTripsAndRejectsTampering() {
    FieldCipher cipher = new FieldCipher(keys());
    String nationalId = "001203004567";

    byte[] first = cipher.encrypt(nationalId);
    byte[] second = cipher.encrypt(nationalId);

    assertThat(cipher.decrypt(first)).isEqualTo(nationalId);
    assertThat(first).isNotEqualTo(second); // fresh IV each time
    assertThat(first[0]).isEqualTo((byte) 1); // key version prefix
    assertThat(new String(first, StandardCharsets.ISO_8859_1)).doesNotContain(nationalId);

    byte[] tampered = first.clone();
    tampered[tampered.length - 1] ^= 1;
    assertThatThrownBy(() -> cipher.decrypt(tampered)).isInstanceOf(IllegalStateException.class);

    byte[] otherVersion = first.clone();
    otherVersion[0] = 9;
    assertThatThrownBy(() -> cipher.decrypt(otherVersion))
        .isInstanceOf(IllegalStateException.class);

    assertThat(cipher.encrypt(null)).isNull();
    assertThat(cipher.decrypt(null)).isNull();
  }

  @Test
  void otherKeyCannotDecrypt() {
    byte[] blob = new FieldCipher(keys()).encrypt("123");
    FieldCipher other = new FieldCipher(keys());
    assertThatThrownBy(() -> other.decrypt(blob)).isInstanceOf(IllegalStateException.class);
  }

  @Test
  void blindIndexIsStableAndKeyed() {
    FieldCryptoProperties props = keys();
    BlindIndex index = new BlindIndex(props);

    assertThat(index.of("001203004567")).isEqualTo(new BlindIndex(props).of("001203004567"));
    assertThat(index.of("001203004567")).hasSize(64).matches("[0-9a-f]+");
    assertThat(index.of("001203004567")).isNotEqualTo(index.of("001203004568"));
    assertThat(new BlindIndex(keys()).of("001203004567")).isNotEqualTo(index.of("001203004567"));
    assertThat(index.of(null)).isNull();
  }

  @Test
  void missingOrShortKeysFailFast() {
    String shortKey = Base64.getEncoder().encodeToString(new byte[16]);
    assertThatThrownBy(() -> new FieldCipher(new FieldCryptoProperties(null, randomKey(), 1)))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("APP_FIELD_ENC_KEY");
    assertThatThrownBy(() -> new FieldCipher(new FieldCryptoProperties(shortKey, randomKey(), 1)))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> new BlindIndex(new FieldCryptoProperties(randomKey(), "", 1)))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("APP_FIELD_HMAC_KEY");
  }
}
