package vn.hrmpig.organization.internal.service;

import org.springframework.http.HttpStatus;
import vn.hrmpig.shared.ErrorCode;

/** Error codes of the organization module (i18n keys on the frontend). */
public enum OrganizationErrorCode implements ErrorCode {
  /** Company code already used in the group. */
  COMPANY_CODE_EXISTS(HttpStatus.CONFLICT),
  /** Employee-code prefix already used in the group. */
  COMPANY_PREFIX_EXISTS(HttpStatus.CONFLICT),
  /** "Mã đơn vị đã tồn tại" (AC5). */
  UNIT_CODE_EXISTS(HttpStatus.CONFLICT),
  /** The unit still has employees; {@code employeeCount} tells how many (AC6). */
  UNIT_HAS_EMPLOYEES(HttpStatus.CONFLICT),
  /** The unit still has sub-units. */
  UNIT_HAS_CHILDREN(HttpStatus.CONFLICT),
  /** Parent is in another company, or is the unit itself / one of its descendants (AC7). */
  UNIT_INVALID_PARENT(HttpStatus.UNPROCESSABLE_CONTENT),
  /** The head is not a working employee of the unit's company (TASK-026 AC9). */
  UNIT_INVALID_HEAD(HttpStatus.UNPROCESSABLE_CONTENT);

  private final HttpStatus status;

  OrganizationErrorCode(HttpStatus status) {
    this.status = status;
  }

  @Override
  public String code() {
    return "ORG_" + name();
  }

  @Override
  public HttpStatus status() {
    return status;
  }
}
