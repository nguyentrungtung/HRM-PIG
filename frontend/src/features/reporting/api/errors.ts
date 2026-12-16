import { ApiError } from '../../../shared/api/client';

const ERROR_KEYS: Record<string, string> = {
  REPORTING_DATE_RANGE_TOO_WIDE: 'reporting.errors.dateRangeTooWide',
  REPORTING_INVALID_DATE_RANGE: 'reporting.errors.invalidDateRange',
  REPORTING_EXPORT_TOO_LARGE: 'reporting.errors.exportTooLarge',
  REPORTING_INVALID_MONTH: 'reporting.errors.invalidMonth',
  REPORTING_UNIT_REQUIRES_COMPANY: 'reporting.errors.unitRequiresCompany',
  COMMON_FORBIDDEN: 'reporting.errors.forbidden',
};

/** Maps a reporting API failure to its i18n message key. */
export function reportingErrorKey(error: unknown): string {
  if (error instanceof ApiError) {
    if (error.status === 403) {
      return 'reporting.errors.forbidden';
    }
    if (error.code && error.code in ERROR_KEYS) {
      return ERROR_KEYS[error.code] ?? 'reporting.errors.failed';
    }
  }
  return 'reporting.errors.failed';
}
