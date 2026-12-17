package vn.hrmpig.correspondence.internal.service;

import org.springframework.http.HttpStatus;
import vn.hrmpig.shared.ErrorCode;

/** Error codes of the correspondence module mapped to RFC 9457 {@code ProblemDetail}. */
public enum CorrespondenceErrorCode implements ErrorCode {
  COR_REGISTER_NOT_FOUND(HttpStatus.NOT_FOUND),
  COR_LETTER_NOT_FOUND(HttpStatus.NOT_FOUND),
  COR_ASSIGNMENT_NOT_FOUND(HttpStatus.NOT_FOUND),
  COR_ATTACHMENT_NOT_FOUND(HttpStatus.NOT_FOUND),
  COR_REGISTER_NAME_EXISTS(HttpStatus.CONFLICT),
  COR_INVALID_STATE(HttpStatus.CONFLICT),
  COR_REGISTER_DIRECTION_MISMATCH(HttpStatus.UNPROCESSABLE_CONTENT),
  COR_REGISTER_INACTIVE(HttpStatus.UNPROCESSABLE_CONTENT),
  COR_APPROVAL_ROUTE_NOT_CONFIGURED(HttpStatus.UNPROCESSABLE_CONTENT),
  COR_INVALID_ASSIGNEE(HttpStatus.UNPROCESSABLE_CONTENT),
  COR_INVALID_AUTHOR(HttpStatus.UNPROCESSABLE_CONTENT),
  COR_SCAN_REQUIRED(HttpStatus.UNPROCESSABLE_CONTENT),
  COR_EMPTY_FILE(HttpStatus.BAD_REQUEST),
  COR_FILE_TOO_LARGE(HttpStatus.BAD_REQUEST),
  COR_ATTACHMENT_READ_FAILED(HttpStatus.BAD_REQUEST),
  COR_INVALID_PAGE(HttpStatus.BAD_REQUEST);

  private final HttpStatus status;

  CorrespondenceErrorCode(HttpStatus status) {
    this.status = status;
  }

  @Override
  public String code() {
    return name();
  }

  @Override
  public HttpStatus status() {
    return status;
  }
}
