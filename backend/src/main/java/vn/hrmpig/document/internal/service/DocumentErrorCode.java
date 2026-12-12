package vn.hrmpig.document.internal.service;

import org.springframework.http.HttpStatus;
import vn.hrmpig.shared.ErrorCode;

/** Error codes for the document module (RFC 9457 {@code code}). */
public enum DocumentErrorCode implements ErrorCode {
  DOC_EMPTY_FILE("DOC_EMPTY_FILE", HttpStatus.BAD_REQUEST),
  DOC_FILE_TOO_LARGE("DOC_FILE_TOO_LARGE", HttpStatus.BAD_REQUEST),
  DOC_UNSUPPORTED_TYPE("DOC_UNSUPPORTED_TYPE", HttpStatus.BAD_REQUEST),
  DOC_VIRUS_DETECTED("DOC_VIRUS_DETECTED", HttpStatus.UNPROCESSABLE_ENTITY),
  DOC_VIRUS_SCAN_UNAVAILABLE("DOC_VIRUS_SCAN_UNAVAILABLE", HttpStatus.SERVICE_UNAVAILABLE),
  DOC_STORAGE_ERROR("DOC_STORAGE_ERROR", HttpStatus.BAD_GATEWAY),
  DOC_SENSITIVE_FORBIDDEN("DOC_SENSITIVE_FORBIDDEN", HttpStatus.FORBIDDEN),
  DOC_NOT_FOUND("DOC_NOT_FOUND", HttpStatus.NOT_FOUND),
  DOC_TYPE_NOT_FOUND("DOC_TYPE_NOT_FOUND", HttpStatus.NOT_FOUND),
  DOC_TYPE_IN_USE("DOC_TYPE_IN_USE", HttpStatus.CONFLICT),
  DOC_TYPE_CODE_TAKEN("DOC_TYPE_CODE_TAKEN", HttpStatus.CONFLICT),
  DOC_EXPIRY_REQUIRED("DOC_EXPIRY_REQUIRED", HttpStatus.BAD_REQUEST),
  DOC_INVALID_DATES("DOC_INVALID_DATES", HttpStatus.BAD_REQUEST);

  private final String code;
  private final HttpStatus status;

  DocumentErrorCode(String code, HttpStatus status) {
    this.code = code;
    this.status = status;
  }

  @Override
  public String code() {
    return code;
  }

  @Override
  public HttpStatus status() {
    return status;
  }
}
