package vn.hrmpig.shared.crypto;

import jakarta.validation.constraints.Min;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.validation.annotation.Validated;

/**
 * Password hashing per ADR-0013: Argon2id behind a {@link DelegatingPasswordEncoder} (prefix {@code
 * {argon2}}), so parameters or algorithms can change and old hashes still verify.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({
  PasswordHashingConfig.Argon2Properties.class,
  FieldCryptoProperties.class,
  ReidCryptoProperties.class
})
public class PasswordHashingConfig {

  private static final String ARGON2 = "argon2";
  private static final int SALT_BYTES = 16;
  private static final int HASH_BYTES = 32;

  @Bean
  PasswordEncoder passwordEncoder(Argon2Properties argon2) {
    Argon2PasswordEncoder encoder =
        new Argon2PasswordEncoder(
            SALT_BYTES, HASH_BYTES, argon2.parallelism(), argon2.memoryKib(), argon2.iterations());
    return new DelegatingPasswordEncoder(ARGON2, Map.of(ARGON2, encoder));
  }

  /**
   * Argon2id cost; defaults are the OWASP minimum of ADR-0013 (m = 19 MiB, t = 2, p = 1).
   *
   * @param memoryKib memory in KiB
   * @param iterations passes over memory
   * @param parallelism lanes
   */
  @Validated
  @ConfigurationProperties("app.crypto.argon2")
  public record Argon2Properties(
      @Min(1024) int memoryKib, @Min(1) int iterations, @Min(1) int parallelism) {}
}
