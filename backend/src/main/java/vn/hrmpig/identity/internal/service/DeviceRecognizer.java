package vn.hrmpig.identity.internal.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.identity.internal.entity.KnownDevice;
import vn.hrmpig.identity.internal.repository.KnownDeviceRepository;

/**
 * Tells a known browser from a new one at sign-in (TASK-023 Q9). A browser is known by a random
 * token in its {@code HRM_DEVICE} cookie; only the token's SHA-256 is stored. A new browser of an
 * account that already has one raises {@link NewDeviceLogin}; the very first sign-in does not.
 */
@Service
public class DeviceRecognizer {

  private static final int TOKEN_BYTES = 32;
  private static final int MAX_USER_AGENT = 512;

  private final KnownDeviceRepository devices;
  private final ApplicationEventPublisher events;
  private final Clock clock;
  private final SecureRandom random = new SecureRandom();

  /** Wires dependencies. */
  public DeviceRecognizer(
      KnownDeviceRepository devices, ApplicationEventPublisher events, Clock clock) {
    this.devices = devices;
    this.events = events;
    this.clock = clock;
  }

  /**
   * Records the sign-in of {@code accountId} from the browser holding {@code token} (may be null).
   *
   * @return a new token to set in the cookie, or empty when the browser is already known
   */
  @Transactional
  public Optional<String> signedIn(UUID accountId, String token, String ip, String userAgent) {
    Instant now = clock.instant();
    String agent =
        userAgent == null
            ? ""
            : userAgent.substring(0, Math.min(userAgent.length(), MAX_USER_AGENT));
    if (token != null && !token.isBlank()) {
      Optional<KnownDevice> known = devices.findByAccountIdAndTokenHash(accountId, sha256(token));
      if (known.isPresent()) {
        known.get().seen(agent, now);
        return Optional.empty();
      }
    }
    boolean firstDevice = !devices.existsByAccountId(accountId);
    String fresh = newToken();
    devices.save(new KnownDevice(accountId, sha256(fresh), agent, now));
    if (!firstDevice) {
      events.publishEvent(new NewDeviceLogin(accountId, now, ip, agent));
    }
    return Optional.of(fresh);
  }

  private String newToken() {
    byte[] bytes = new byte[TOKEN_BYTES];
    random.nextBytes(bytes);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }

  private static String sha256(String raw) {
    try {
      return HexFormat.of()
          .formatHex(
              MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 missing", e);
    }
  }
}
