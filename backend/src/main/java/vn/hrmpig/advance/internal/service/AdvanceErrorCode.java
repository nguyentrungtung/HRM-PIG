package vn.hrmpig.advance.internal.service;

import org.springframework.http.HttpStatus;
import vn.hrmpig.shared.ErrorCode;

/** Error codes of the advance module (RFC 9457 {@code code}). */
public enum AdvanceErrorCode implements ErrorCode {
  ADVANCE_NOT_FOUND(HttpStatus.NOT_FOUND),
  ADVANCE_LINE_NOT_FOUND(HttpStatus.NOT_FOUND),
  ADVANCE_RECEIPT_NOT_FOUND(HttpStatus.NOT_FOUND),
  ADVANCE_CANNOT_CANCEL(HttpStatus.CONFLICT),
  ADVANCE_INVALID_STATE(HttpStatus.CONFLICT),
  ADVANCE_LINE_ASSET_EXISTS(HttpStatus.CONFLICT),
  ADVANCE_RECEIPT_OR_REASON_REQUIRED(HttpStatus.UNPROCESSABLE_CONTENT),
  ADVANCE_INVALID_EMPLOYEE(HttpStatus.UNPROCESSABLE_CONTENT),
  ADVANCE_INVALID_RECEIPT(HttpStatus.UNPROCESSABLE_CONTENT),
  ADVANCE_RECEIPT_TOO_LARGE(HttpStatus.BAD_REQUEST),
  ADVANCE_SETTLEMENT_METHOD_REQUIRED(HttpStatus.BAD_REQUEST),
  ADVANCE_INVALID_PAGE(HttpStatus.BAD_REQUEST);

  private final HttpStatus status;

  AdvanceErrorCode(HttpStatus status) {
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
