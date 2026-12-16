package vn.hrmpig.reporting.internal.service;

import org.springframework.http.HttpStatus;
import vn.hrmpig.shared.ErrorCode;

/** Error codes of the reporting module (i18n keys on the frontend). */
public enum ReportingErrorCode implements ErrorCode {
  /** Audit log filter date window exceeds 12 months (UC-31 E1). */
  DATE_RANGE_TOO_WIDE(HttpStatus.UNPROCESSABLE_CONTENT),
  /** Audit log {@code from} date is after {@code to}. */
  INVALID_DATE_RANGE(HttpStatus.UNPROCESSABLE_CONTENT),
  /** Audit log export matches more than 10,000 rows (NFR-01). */
  EXPORT_TOO_LARGE(HttpStatus.UNPROCESSABLE_CONTENT),
  /** Invalid {@code YYYY-MM} reporting month parameter. */
  INVALID_MONTH(HttpStatus.BAD_REQUEST),
  /** Filtering by {@code unitId} requires a single resolved {@code companyId}. */
  UNIT_REQUIRES_COMPANY(HttpStatus.BAD_REQUEST);

  private final HttpStatus status;

  ReportingErrorCode(HttpStatus status) {
    this.status = status;
  }

  @Override
  public String code() {
    return "REPORTING_" + name();
  }

  @Override
  public HttpStatus status() {
    return status;
  }
}
