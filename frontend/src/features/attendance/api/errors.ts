import { ApiError } from '../../../shared/api/client';

const ERROR_KEYS: Partial<Record<string, string>> = {
  ATT_DUPLICATE_SHIFT_NAME: 'attendance.errors.duplicateShiftName',
  ATT_SHIFT_ZERO_DURATION: 'attendance.errors.zeroDuration',
  ATT_SHIFT_BREAK_TOO_LONG: 'attendance.errors.breakTooLong',
  ATT_SHIFT_IN_USE: 'attendance.errors.shiftInUse',
  ATT_DUPLICATE_HOLIDAY_DATE: 'attendance.errors.duplicateHoliday',
  ATT_SHIFT_ASSIGNMENT_OVERLAP: 'attendance.errors.overlap',
  ATT_INVALID_ASSIGNMENT_TARGET: 'attendance.errors.invalidTarget',
  ATT_INVALID_DATE_RANGE: 'attendance.errors.invalidRange',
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
