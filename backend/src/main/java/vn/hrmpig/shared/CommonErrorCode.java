package vn.hrmpig.shared;

import org.springframework.http.HttpStatus;

/** Error codes shared by every module. */
public enum CommonErrorCode implements ErrorCode {
  VALIDATION_FAILED(HttpStatus.BAD_REQUEST),
  UNAUTHENTICATED(HttpStatus.UNAUTHORIZED),
  FORBIDDEN(HttpStatus.FORBIDDEN),
  NOT_FOUND(HttpStatus.NOT_FOUND),
  CONFLICT(HttpStatus.CONFLICT),
  INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR);

  private final HttpStatus status;

  CommonErrorCode(HttpStatus status) {
    this.status = status;
  }

  @Override
  public String code() {
    return "COMMON_" + name();
  }

  @Override
  public HttpStatus status() {
    return status;
  }
}
