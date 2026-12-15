package vn.hrmpig.identity.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import vn.hrmpig.shared.BaseEntity;

/** A browser the account signed in from (TASK-023, BR-40): only the cookie token's SHA-256. */
@Entity
@Table(name = "iam_known_device")
public class KnownDevice extends BaseEntity {

  @Column(name = "account_id", nullable = false, updatable = false)
  private UUID accountId;

  @Column(name = "token_hash", nullable = false, length = 64, updatable = false)
  private String tokenHash;

  @Column(name = "user_agent", nullable = false, length = 512)
  private String userAgent;

  @Column(name = "last_seen_at", nullable = false)
  private Instant lastSeenAt;

  /** For JPA only. */
  protected KnownDevice() {}

  /** A browser first seen now. */
  public KnownDevice(UUID accountId, String tokenHash, String userAgent, Instant now) {
    this.accountId = accountId;
    this.tokenHash = tokenHash;
    this.userAgent = userAgent;
    this.lastSeenAt = now;
  }

  /** The browser signed in again. */
  public void seen(String userAgent, Instant now) {
    this.userAgent = userAgent;
    this.lastSeenAt = now;
  }

  public UUID getAccountId() {
    return accountId;
  }

  public String getTokenHash() {
    return tokenHash;
  }

  public String getUserAgent() {
    return userAgent;
  }

  public Instant getLastSeenAt() {
    return lastSeenAt;
  }
}
