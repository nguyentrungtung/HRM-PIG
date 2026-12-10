package vn.hrmpig.identity.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import vn.hrmpig.shared.BaseEntity;

/** A single-use link token (ADR-0013): only its SHA-256 is stored. */
@Entity
@Table(name = "iam_one_time_token")
public class OneTimeToken extends BaseEntity {

  /** What the token is for. */
  public static final String INVITE = "INVITE";

  @Column(name = "account_id", nullable = false, updatable = false)
  private UUID accountId;

  @Column(name = "purpose", nullable = false, length = 20, updatable = false)
  private String purpose;

  @Column(name = "token_hash", nullable = false, length = 64, updatable = false)
  private String tokenHash;

  @Column(name = "expires_at", nullable = false, updatable = false)
  private Instant expiresAt;

  @Column(name = "used_at")
  private Instant usedAt;

  /** For JPA only. */
  protected OneTimeToken() {}

  /** A token of {@code accountId} valid until {@code expiresAt}. */
  public OneTimeToken(UUID accountId, String purpose, String tokenHash, Instant expiresAt) {
    this.accountId = accountId;
    this.purpose = purpose;
    this.tokenHash = tokenHash;
    this.expiresAt = expiresAt;
  }

  /** Not used yet and not expired. */
  public boolean isUsable(Instant now) {
    return usedAt == null && now.isBefore(expiresAt);
  }

  /** Spends the token (also used to revoke it). */
  public void use(Instant now) {
    this.usedAt = now;
  }

  public UUID getAccountId() {
    return accountId;
  }

  public String getPurpose() {
    return purpose;
  }
}
