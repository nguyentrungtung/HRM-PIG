package vn.hrmpig.calendar.internal.service;

import org.springframework.http.HttpStatus;
import vn.hrmpig.shared.ErrorCode;

/** Error codes of the calendar module. */
public enum CalendarErrorCode implements ErrorCode {
  INVALID_TIME_RANGE(HttpStatus.BAD_REQUEST),
  INVALID_RECURRENCE(HttpStatus.BAD_REQUEST),
  INVALID_AUDIENCE(HttpStatus.UNPROCESSABLE_CONTENT),
  BOOKING_INVALID_SLOT(HttpStatus.BAD_REQUEST),
  BOOKING_CONFLICT(HttpStatus.CONFLICT),
  BOOKING_NOT_EDITABLE(HttpStatus.CONFLICT),
  BOOKING_NOT_FOUND(HttpStatus.NOT_FOUND),
  BOOKER_NOT_EMPLOYEE(HttpStatus.UNPROCESSABLE_CONTENT),
  ROOM_NOT_FOUND(HttpStatus.NOT_FOUND),
  ROOM_INACTIVE(HttpStatus.CONFLICT),
  ROOM_NAME_TAKEN(HttpStatus.CONFLICT),
  EVENT_MANAGED_BY_BOOKING(HttpStatus.CONFLICT);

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
