package vn.hrmpig.attendance.internal.service;

import org.springframework.http.HttpStatus;
import vn.hrmpig.shared.ErrorCode;

/** Error codes of the attendance module (i18n keys on the frontend). */
public enum AttendanceErrorCode implements ErrorCode {
  /** Another shift in the company already uses this name. */
  DUPLICATE_SHIFT_NAME(HttpStatus.CONFLICT),
  /** Shift start time equals end time (UC-11 E1). */
  SHIFT_ZERO_DURATION(HttpStatus.UNPROCESSABLE_CONTENT),
  /** Break duration is equal to or longer than the shift itself. */
  SHIFT_BREAK_TOO_LONG(HttpStatus.UNPROCESSABLE_CONTENT),
  /** Weekly shift sessions overlap, repeat, mix FULL with halves or have an invalid weekday. */
  SHIFT_SESSION_INVALID(HttpStatus.UNPROCESSABLE_CONTENT),
  /** Timesheet rule with unordered buckets, an unknown symbol code or a symbol used twice. */
  RULE_INVALID(HttpStatus.UNPROCESSABLE_CONTENT),
  /** Shift cannot be deleted because at least one assignment uses it. */
  SHIFT_IN_USE(HttpStatus.CONFLICT),
  /** Another holiday in the company already exists on this date. */
  DUPLICATE_HOLIDAY_DATE(HttpStatus.CONFLICT),
  /** Two shift assignments for the same unit or employee overlap in dates (US-19 AC3). */
  SHIFT_ASSIGNMENT_OVERLAP(HttpStatus.UNPROCESSABLE_CONTENT),
  /** Target unit or employee is missing, mismatched, or not in the company. */
  INVALID_ASSIGNMENT_TARGET(HttpStatus.UNPROCESSABLE_CONTENT),
  /** End date is earlier than start date. */
  INVALID_DATE_RANGE(HttpStatus.UNPROCESSABLE_CONTENT),
  /** Web punch IP and GPS are outside the allowed branch area or unconfigured (US-20, BR-18). */
  OUTSIDE_ALLOWED_AREA(HttpStatus.UNPROCESSABLE_CONTENT),
  /** Caller account is not linked to an employee record. */
  EMPLOYEE_NOT_LINKED(HttpStatus.NOT_FOUND),
  /** Attendance location CIDR or GPS configuration is invalid. */
  INVALID_LOCATION_CONFIG(HttpStatus.BAD_REQUEST),
  /** Unit is missing or does not belong to the company. */
  INVALID_UNIT(HttpStatus.UNPROCESSABLE_CONTENT),
  /** Another import mapping in the company already uses this name. */
  DUPLICATE_MAPPING_NAME(HttpStatus.CONFLICT),
  /** Uploaded attendance file is empty, too large, or unsupported format. */
  INVALID_IMPORT_FILE(HttpStatus.BAD_REQUEST),
  /** Import mapping configuration is invalid or referenced columns are missing in the file. */
  INVALID_IMPORT_MAPPING(HttpStatus.UNPROCESSABLE_CONTENT),
  /** The month has no timesheet yet: compute it first. */
  TIMESHEET_NOT_FOUND(HttpStatus.NOT_FOUND),
  /** The month is closed: it cannot be recomputed or edited (TASK-036 AC4). */
  TIMESHEET_CLOSED(HttpStatus.CONFLICT),
  /** A hand-set day with an unknown code, a wrong number of codes, or outside the month (AC17). */
  TIMESHEET_DAY_INVALID(HttpStatus.UNPROCESSABLE_CONTENT),
  /**
   * Reduced hours that overlap, run backwards, exceed 3 days of menstruation or not a woman (Q16).
   */
  REDUCED_HOURS_INVALID(HttpStatus.UNPROCESSABLE_CONTENT),
  /** Requests still waiting on days of the month: close refused unless forced (AC34). */
  TIMESHEET_PENDING_REQUESTS(HttpStatus.CONFLICT),
  /** Reopen of a month that is not closed (AC35). */
  TIMESHEET_NOT_CLOSED(HttpStatus.CONFLICT),
  /** Not enough annual leave left for the days ticked "Áp dụng phép" (AC18). */
  LEAVE_NOT_ENOUGH(HttpStatus.UNPROCESSABLE_CONTENT);

  private final HttpStatus status;

  AttendanceErrorCode(HttpStatus status) {
    this.status = status;
  }

  @Override
  public String code() {
    return "ATT_" + name();
  }

  @Override
  public HttpStatus status() {
    return status;
  }
}
