package vn.hrmpig.attendance.internal.service;

import org.springframework.http.HttpStatus;
import vn.hrmpig.shared.ErrorCode;

/** Error codes of the attendance module (i18n keys on the frontend). */
public enum AttendanceErrorCode implements ErrorCode {
  /** Another shift in the company already uses this name. */
  DUPLICATE_SHIFT_NAME(HttpStatus.CONFLICT),
  /** Shift start time equals end time (UC-11 E1). */
  SHIFT_ZERO_DURATION(HttpStatus.UNPROCESSABLE_CONTENT),
  /** Break duration is equal to or longer than the shift itself. */
  SHIFT_BREAK_TOO_LONG(HttpStatus.UNPROCESSABLE_CONTENT),
  /** Shift cannot be deleted because at least one assignment uses it. */
  SHIFT_IN_USE(HttpStatus.CONFLICT),
  /** Another holiday in the company already exists on this date. */
  DUPLICATE_HOLIDAY_DATE(HttpStatus.CONFLICT),
  /** Two shift assignments for the same unit or employee overlap in dates (US-19 AC3). */
  SHIFT_ASSIGNMENT_OVERLAP(HttpStatus.UNPROCESSABLE_CONTENT),
  /** Target unit or employee is missing, mismatched, or not in the company. */
  INVALID_ASSIGNMENT_TARGET(HttpStatus.UNPROCESSABLE_CONTENT),
  /** End date is earlier than start date. */
  INVALID_DATE_RANGE(HttpStatus.UNPROCESSABLE_CONTENT);

  private final HttpStatus status;

  AttendanceErrorCode(HttpStatus status) {
    this.status = status;
  }

  @Override
  public String code() {
    return "ATT_" + name();
  }

  @Override
  public HttpStatus status() {
    return status;
  }
}
