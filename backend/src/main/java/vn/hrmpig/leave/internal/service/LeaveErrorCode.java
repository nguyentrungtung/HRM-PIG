package vn.hrmpig.leave.internal.service;

import org.springframework.http.HttpStatus;
import vn.hrmpig.shared.ErrorCode;

/** Error codes of the leave module (i18n keys on the frontend). */
public enum LeaveErrorCode implements ErrorCode {
  /** Days must be a non-zero (for adjustments) or non-negative multiple of 0.5 (US-18). */
  INVALID_HALF_DAY_STEP(HttpStatus.UNPROCESSABLE_CONTENT),
  /** Carry-over expiry month/day is not a valid calendar day (e.g. February 31). */
  INVALID_EXPIRY_DATE(HttpStatus.UNPROCESSABLE_CONTENT);

  private final HttpStatus status;

  LeaveErrorCode(HttpStatus status) {
    this.status = status;
  }

  @Override
  public String code() {
    return "LV_" + name();
  }

  @Override
  public HttpStatus status() {
    return status;
  }
}
