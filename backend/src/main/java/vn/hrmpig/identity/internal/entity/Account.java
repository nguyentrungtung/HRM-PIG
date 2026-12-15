package vn.hrmpig.identity.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import vn.hrmpig.shared.BaseEntity;

/**
 * Login account (TAI_KHOAN). Holds the consecutive-failure counter and the temporary lock of AC3.
 */
@Entity
@Table(name = "iam_account")
public class Account extends BaseEntity {

  /** Consecutive failures that lock the account (AC3). */
  public static final int MAX_FAILED_ATTEMPTS = 5;

  /** How long a lock lasts before it lifts by itself (Q4). */
  public static final Duration LOCK_DURATION = Duration.ofMinutes(15);

  /** {@link #getDisabledReason()} of an account locked because its employee left (BR-41). */
  public static final String LEFT = "LEFT";

  @Column(name = "email", nullable = false, length = 254)
  private String email;

  @Column(name = "password_hash", nullable = false)
  private String passwordHash;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 20)
  private AccountStatus status;

  @Column(name = "failed_attempts", nullable = false)
  private int failedAttempts;

  @Column(name = "locked_until")
  private Instant lockedUntil;

  @Column(name = "system_admin", nullable = false)
  private boolean systemAdmin;

  /** Last day the account may be used: its employee's last working day (TASK-023). */
  @Column(name = "deactivate_after")
  private LocalDate deactivateAfter;

  /** Why the account is locked: {@link #LEFT}, or null when an administrator locked it. */
  @Column(name = "disabled_reason", length = 20)
  private String disabledReason;

  /** For JPA only. */
  protected Account() {}

  /** Creates an account with an already hashed password. */
  public Account(String email, String passwordHash, AccountStatus status) {
    this.email = email;
    this.passwordHash = passwordHash;
    this.status = status;
  }

  /** Placeholder hash of an invited account: matches no password (TASK-015). */
  public static final String NO_PASSWORD = "!invited"; // not a secret, kit:allow-secret

  /** A new account waiting for its owner to set a password from the invitation (US-09 AC1). */
  public static Account invited(String email) {
    return new Account(email, NO_PASSWORD, AccountStatus.PENDING);
  }

  /** The owner set a password from the invitation link. */
  public void activate(String newPasswordHash) {
    this.passwordHash = newPasswordHash;
    this.status = AccountStatus.ACTIVE;
    recordSuccess();
  }

  /** The owner chose a new password (TASK-023, BR-39). */
  public void changePassword(String newPasswordHash) {
    this.passwordHash = newPasswordHash;
    recordSuccess();
  }

  /** Locks the account: its sessions end on their next request (US-09 AC2). */
  public void disable() {
    this.status = AccountStatus.DISABLED;
    this.disabledReason = null;
  }

  /**
   * Unlocks: back to active, or to pending when the invitation was never accepted. A planned lock
   * for leaving is dropped too (TASK-023 Q5).
   */
  public void enable() {
    this.status = NO_PASSWORD.equals(passwordHash) ? AccountStatus.PENDING : AccountStatus.ACTIVE;
    this.deactivateAfter = null;
    this.disabledReason = null;
    recordSuccess();
  }

  /** Sets (or with null clears) the last day the account may be used (BR-41). */
  public void scheduleDeactivation(LocalDate lastDay) {
    this.deactivateAfter = lastDay;
  }

  /** The employee's last working day is over: lock for leaving (BR-41). */
  public void deactivateForLeaving() {
    this.status = AccountStatus.DISABLED;
    this.disabledReason = LEFT;
  }

  /** Active, and its employee's last working day is not over on {@code today}. */
  public boolean isActiveOn(LocalDate today) {
    return status == AccountStatus.ACTIVE && !hasLeft(today);
  }

  /** Locked for leaving, or past the last working day though the job has not run yet. */
  public boolean hasLeft(LocalDate today) {
    return LEFT.equals(disabledReason)
        || (deactivateAfter != null && today.isAfter(deactivateAfter));
  }

  /** Makes this account the system administrator (sees the whole group, TASK-013 Q3). */
  public void grantSystemAdmin() {
    this.systemAdmin = true;
  }

  /** True while a temporary lock is in force. */
  public boolean isLocked(Instant now) {
    return lockedUntil != null && now.isBefore(lockedUntil);
  }

  /** Counts a wrong password; the fifth in a row locks the account for {@link #LOCK_DURATION}. */
  public void recordFailure(Instant now) {
    if (lockedUntil != null && !isLocked(now)) {
      failedAttempts = 0;
      lockedUntil = null;
    }
    failedAttempts++;
    if (failedAttempts >= MAX_FAILED_ATTEMPTS) {
      lockedUntil = now.plus(LOCK_DURATION);
    }
  }

  /** A successful login clears the counter and any expired lock. */
  public void recordSuccess() {
    failedAttempts = 0;
    lockedUntil = null;
  }

  public String getEmail() {
    return email;
  }

  public String getPasswordHash() {
    return passwordHash;
  }

  public AccountStatus getStatus() {
    return status;
  }

  public int getFailedAttempts() {
    return failedAttempts;
  }

  public Instant getLockedUntil() {
    return lockedUntil;
  }

  public boolean isSystemAdmin() {
    return systemAdmin;
  }

  public LocalDate getDeactivateAfter() {
    return deactivateAfter;
  }

  public String getDisabledReason() {
    return disabledReason;
  }
}
