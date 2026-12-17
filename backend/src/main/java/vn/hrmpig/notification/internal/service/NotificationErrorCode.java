package vn.hrmpig.notification.internal.service;

import org.springframework.http.HttpStatus;
import vn.hrmpig.shared.ErrorCode;

/** Error codes of the notification module. */
public enum NotificationErrorCode implements ErrorCode {
  INVALID_TARGET_UNIT(HttpStatus.UNPROCESSABLE_CONTENT),
  TOO_MANY_ATTACHMENTS(HttpStatus.UNPROCESSABLE_CONTENT),
  EMPTY_CONTENT(HttpStatus.UNPROCESSABLE_CONTENT),
  ATTACHMENT_NOT_FOUND(HttpStatus.UNPROCESSABLE_CONTENT),
  FILE_TOO_LARGE(HttpStatus.UNPROCESSABLE_CONTENT),
  INVALID_ATTACHMENT(HttpStatus.BAD_REQUEST),
  STREAM_CAPACITY_EXCEEDED(HttpStatus.SERVICE_UNAVAILABLE);

  private final HttpStatus status;

  NotificationErrorCode(HttpStatus status) {
    this.status = status;
  }

  @Override
  public String code() {
    return "NTF_" + name();
  }

  @Override
  public HttpStatus status() {
    return status;
  }
}
