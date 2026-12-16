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
  /**
   * A custom field value is missing, of the wrong kind or for an unknown field ({@code errors}).
   */
  CUSTOM_VALUE(HttpStatus.UNPROCESSABLE_CONTENT),
  /** Another active custom field of the company has this name (US-03). */
  CUSTOM_FIELD_EXISTS(HttpStatus.CONFLICT),
  /**
   * The custom field change is not allowed: type change, removed option, options or count limit.
   */
  CUSTOM_FIELD(HttpStatus.UNPROCESSABLE_CONTENT),
  /** A transfer or concurrent post names a unit or manager outside the employee's company. */
  ASSIGNMENT_COMPANY(HttpStatus.UNPROCESSABLE_CONTENT),
  /** The work-history change is not allowed (dates, a row that is not pending or concurrent). */
  ASSIGNMENT(HttpStatus.UNPROCESSABLE_CONTENT),
  /** A transfer must start after the current post started. */
  TRANSFER_DATE(HttpStatus.UNPROCESSABLE_CONTENT),
  /** The employee already has a pending transfer; cancel it first. */
  TRANSFER_PENDING(HttpStatus.CONFLICT),
  /** Unit, title or direct manager change only through a transfer (FR-05). */
  TRANSFER_REQUIRED(HttpStatus.UNPROCESSABLE_CONTENT),
  /** The last working day is before the hire date (TASK-023 AC15). */
  LEAVING_INVALID(HttpStatus.UNPROCESSABLE_CONTENT),
  /** The employee has already left: leaving can no longer change (TASK-023 AC16). */
  LEAVING_NOT_CANCELLABLE(HttpStatus.CONFLICT),
  /** The account has no employee record ("my profile"). */
  PROFILE_NOT_LINKED(HttpStatus.NOT_FOUND),
  /** Pseudonymized records cannot be modified directly (US-52, TASK-073). */
  PSEUDONYMIZED(HttpStatus.CONFLICT);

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
