package vn.hrmpig.identity.internal.service;

import org.springframework.http.HttpStatus;
import vn.hrmpig.shared.ErrorCode;

/** Error codes of the identity module (i18n keys on the frontend). */
public enum IdentityErrorCode implements ErrorCode {
  /** Wrong e-mail or password — never says which (AC2). */
  BAD_CREDENTIALS(HttpStatus.UNAUTHORIZED),
  /** Too many failures, locked for 15 minutes (AC3). */
  ACCOUNT_LOCKED(HttpStatus.UNAUTHORIZED),
  /** Another role of the company has this name (case-insensitive). */
  ROLE_NAME_EXISTS(HttpStatus.CONFLICT),
  /** The role is still assigned; {@code accounts} lists who holds it (US-08 AC3). */
  ROLE_IN_USE(HttpStatus.CONFLICT),
  /** Another account has this e-mail (BR-04, US-09 AC3). */
  EMAIL_EXISTS(HttpStatus.CONFLICT),
  /** Activation link unknown, used or expired — never says which. */
  TOKEN_INVALID(HttpStatus.BAD_REQUEST),
  /** The caller may not grant more than they hold, nor the group scope (TASK-015 AC7). */
  PRIVILEGE_ESCALATION(HttpStatus.FORBIDDEN),
  /** Role of another company, or a unit missing / outside the role's company. */
  INVALID_ASSIGNMENT(HttpStatus.UNPROCESSABLE_CONTENT),
  /** The current password given to change it is wrong (TASK-023 AC9). */
  WRONG_PASSWORD(HttpStatus.BAD_REQUEST),
  /**
   * The new password breaks BR-39; {@code reason} is TOO_SHORT, TOO_LONG, COMMON or
   * SAME_AS_CURRENT.
   */
  WEAK_PASSWORD(HttpStatus.BAD_REQUEST),
  /**
   * The password is right but the account was locked because its employee left (TASK-023 AC7, Q4).
   */
  ACCOUNT_DEACTIVATED(HttpStatus.FORBIDDEN),
  /** The employee profile with this e-mail has already left (BR-41, TASK-078 AC4). */
  EMPLOYEE_LEFT(HttpStatus.UNPROCESSABLE_CONTENT);

  private final HttpStatus status;

  IdentityErrorCode(HttpStatus status) {
    this.status = status;
  }

  @Override
  public String code() {
    return "IDENTITY_" + name();
  }

  @Override
  public HttpStatus status() {
    return status;
  }
}
