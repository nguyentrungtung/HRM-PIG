import { ApiError } from '../../../shared/api/client';

const ERROR_KEYS: Partial<Record<string, string>> = {
  ATT_DUPLICATE_SHIFT_NAME: 'attendance.errors.duplicateShiftName',
  ATT_SHIFT_ZERO_DURATION: 'attendance.errors.zeroDuration',
  ATT_SHIFT_BREAK_TOO_LONG: 'attendance.errors.breakTooLong',
  ATT_SHIFT_SESSION_INVALID: 'attendance.errors.sessionInvalid',
  ATT_SHIFT_IN_USE: 'attendance.errors.shiftInUse',
  ATT_DUPLICATE_HOLIDAY_DATE: 'attendance.errors.duplicateHoliday',
  ATT_SHIFT_ASSIGNMENT_OVERLAP: 'attendance.errors.overlap',
  ATT_INVALID_ASSIGNMENT_TARGET: 'attendance.errors.invalidTarget',
  ATT_INVALID_DATE_RANGE: 'attendance.errors.invalidRange',
  ATT_OUTSIDE_ALLOWED_AREA: 'attendance.errors.outsideAllowedArea',
  ATT_EMPLOYEE_NOT_LINKED: 'attendance.errors.employeeNotLinked',
  ATT_INVALID_LOCATION_CONFIG: 'attendance.errors.invalidLocation',
  ATT_DUPLICATE_MAPPING_NAME: 'attendance.errors.duplicateMappingName',
  ATT_INVALID_IMPORT_MAPPING: 'attendance.errors.invalidImportMapping',
  ATT_INVALID_IMPORT_FILE: 'attendance.errors.invalidImportFile',
  ATT_TIMESHEET_NOT_FOUND: 'attendance.errors.timesheetNotFound',
  ATT_TIMESHEET_CLOSED: 'attendance.errors.timesheetClosed',
  ATT_TIMESHEET_DAY_INVALID: 'attendance.errors.timesheetDayInvalid',
  ATT_TIMESHEET_PENDING_REQUESTS: 'attendance.errors.pendingRequests',
  ATT_TIMESHEET_NOT_CLOSED: 'attendance.errors.timesheetNotClosed',
  ATT_LEAVE_NOT_ENOUGH: 'attendance.errors.leaveNotEnough',
  ATT_REDUCED_HOURS_INVALID: 'attendance.errors.reducedHoursInvalid',
  ATT_RULE_INVALID: 'attendance.errors.invalidRule',
  COMMON_VALIDATION_FAILED: 'attendance.errors.validation',
  EMPLOYEE_ATTENDANCE_CODE_EXISTS: 'employee.errors.attendanceCodeExists',
  COMMON_CONFLICT: 'attendance.errors.conflict',
  COMMON_FORBIDDEN: 'attendance.errors.forbidden',
};

/** i18n key of an attendance error; unknown failures get the generic message. */
export function errorKey(error: Error): string {
  if (error instanceof ApiError && error.code) {
    return ERROR_KEYS[error.code] ?? 'attendance.errors.failed';
  }
  return 'attendance.errors.failed';
}

/** Values for the message of an attendance error, e.g. the leave left (`ATT_LEAVE_NOT_ENOUGH`). */
export function errorValues(error: Error): Record<string, string | number> {
  if (!(error instanceof ApiError)) {
    return {};
  }
  const values: Record<string, string | number> = {};
  for (const [key, value] of Object.entries(error.properties)) {
    if (typeof value === 'string' || typeof value === 'number') {
      values[key] = value;
    }
  }
  return values;
}
