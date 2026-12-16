package vn.hrmpig.calendar.internal.service;

import org.springframework.http.HttpStatus;
import vn.hrmpig.shared.ErrorCode;

/** Error codes of the calendar module. */
public enum CalendarErrorCode implements ErrorCode {
  INVALID_TIME_RANGE(HttpStatus.BAD_REQUEST),
  INVALID_RECURRENCE(HttpStatus.BAD_REQUEST),
  INVALID_AUDIENCE(HttpStatus.UNPROCESSABLE_CONTENT);

  private final HttpStatus status;

  CalendarErrorCode(HttpStatus status) {
    this.status = status;
  }

  @Override
  public String code() {
    return "CAL_" + name();
  }

  @Override
  public HttpStatus status() {
    return status;
  }
}
