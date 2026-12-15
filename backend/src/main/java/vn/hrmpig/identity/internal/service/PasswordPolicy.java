package vn.hrmpig.identity.internal.service;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;
import vn.hrmpig.shared.BusinessException;

/**
 * Password rules of BR-39 / ADR-0014 (NIST 800-63B): 10–128 characters, no character classes
 * forced, no common password. The common list ({@code identity/common-passwords.txt}, see its
 * NOTICE) is loaded once and compared case-insensitively, offline.
 */
@Component
public class PasswordPolicy {

  /** Shortest accepted password. */
  public static final int MIN_LENGTH = 10;

  /** Longest accepted password. */
  public static final int MAX_LENGTH = 128;

  private static final String LIST = "identity/common-passwords.txt";

  private final Set<String> common;

  /** Loads the bundled list of common passwords. */
  public PasswordPolicy() {
    this.common = load();
  }

  /**
   * Accepts the password or throws 400 {@code IDENTITY_WEAK_PASSWORD} with a {@code reason}: {@code
   * TOO_SHORT}, {@code TOO_LONG} or {@code COMMON}.
   */
  public void check(String password) {
    if (password == null || password.length() < MIN_LENGTH) {
      throw weak("TOO_SHORT");
    }
    if (password.length() > MAX_LENGTH) {
      throw weak("TOO_LONG");
    }
    if (common.contains(password.toLowerCase(Locale.ROOT))) {
      throw weak("COMMON");
    }
  }

  /** Number of common passwords loaded. */
  public int size() {
    return common.size();
  }

  /** 400 {@code IDENTITY_WEAK_PASSWORD} with the given reason. */
  static BusinessException weak(String reason) {
    return new BusinessException(
        IdentityErrorCode.WEAK_PASSWORD, "Password not accepted", Map.of("reason", reason));
  }

  private static Set<String> load() {
    InputStream in = PasswordPolicy.class.getClassLoader().getResourceAsStream(LIST);
    if (in == null) {
      throw new IllegalStateException("missing resource " + LIST);
    }
    Set<String> passwords = new HashSet<>(16_384);
    try (BufferedReader reader =
        new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
      String line;
      while ((line = reader.readLine()) != null) {
        if (!line.isEmpty()) {
          passwords.add(line.toLowerCase(Locale.ROOT));
        }
      }
    } catch (IOException e) {
      throw new UncheckedIOException("cannot read " + LIST, e);
    }
    return Set.copyOf(passwords);
  }
}
