package vn.hrmpig.employee.internal.service;

import org.springframework.http.HttpStatus;
import vn.hrmpig.shared.ErrorCode;

/** Error codes of the employee module (i18n keys on the frontend). */
public enum EmployeeErrorCode implements ErrorCode {
  /** A working employee of the group already has this national id (BR-04). */
  NATIONAL_ID_EXISTS(HttpStatus.CONFLICT),
  /** Another record of the group has this e-mail. */
  EMAIL_EXISTS(HttpStatus.CONFLICT),
  /** Another record of the company has this attendance code. */
  ATTENDANCE_CODE_EXISTS(HttpStatus.CONFLICT),
  /** The login account with this e-mail is already linked to another record. */
  ACCOUNT_LINKED(HttpStatus.CONFLICT),
  /** The unit does not belong to the record's company. */
  INVALID_UNIT(HttpStatus.UNPROCESSABLE_CONTENT),
  /** The company of a record cannot change here (transfers: TASK-018). */
  COMPANY_CHANGE(HttpStatus.UNPROCESSABLE_CONTENT),
  /** The direct manager is the record itself, of another company or not working (TASK-026). */
  INVALID_MANAGER(HttpStatus.UNPROCESSABLE_CONTENT),
  /** Another contract of the employee is in force on some of these days (BR-06). */
  CONTRACT_OVERLAP(HttpStatus.CONFLICT),
  /** Another contract of the company has this number (US-07). */
  CONTRACT_NUMBER_EXISTS(HttpStatus.CONFLICT),
  /** The scan is not a stored document of this employee. */
  CONTRACT_SCAN(HttpStatus.UNPROCESSABLE_CONTENT),
  /** A terminated contract cannot change, or the termination day is outside the contract. */
  CONTRACT_TERMINATION(HttpStatus.UNPROCESSABLE_CONTENT),
  /** The header row of an import file lacks template columns ({@code missingColumns}). */
  IMPORT_COLUMNS(HttpStatus.UNPROCESSABLE_CONTENT),
  /** The import file is not a readable .xlsx, is empty, too big or has too many rows. */
  IMPORT_FILE(HttpStatus.UNPROCESSABLE_CONTENT),
  /** The account has no employee record ("my profile"). */
  PROFILE_NOT_LINKED(HttpStatus.NOT_FOUND);

  private final HttpStatus status;

  EmployeeErrorCode(HttpStatus status) {
    this.status = status;
  }

  @Override
  public String code() {
    return "EMPLOYEE_" + name();
  }

  @Override
  public HttpStatus status() {
    return status;
  }
}
