import { ApiError } from '../../../shared/api/client';

const ERROR_KEYS: Partial<Record<string, string>> = {
  LV_INVALID_HALF_DAY_STEP: 'leave.errors.halfDayStep',
  LV_INVALID_EXPIRY_DATE: 'leave.errors.expiryDate',
  COMMON_CONFLICT: 'leave.errors.conflict',
  COMMON_FORBIDDEN: 'leave.errors.forbidden',
};

/** i18n key of a leave error; unknown failures get the generic message. */
export function errorKey(error: Error): string {
  if (error instanceof ApiError && error.code) {
    return ERROR_KEYS[error.code] ?? 'leave.errors.failed';
  }
  return 'leave.errors.failed';
}
