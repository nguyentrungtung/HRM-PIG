package vn.hrmpig.identity.internal.service;

import org.springframework.http.HttpStatus;
import vn.hrmpig.shared.ErrorCode;

/** Error codes of the identity module (i18n keys on the frontend). */
public enum IdentityErrorCode implements ErrorCode {
  /** Wrong e-mail or password — never says which (AC2). */
  BAD_CREDENTIALS(HttpStatus.UNAUTHORIZED),
  /** Too many failures, locked for 15 minutes (AC3). */
  ACCOUNT_LOCKED(HttpStatus.UNAUTHORIZED);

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
