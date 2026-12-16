import { describe, expect, it } from 'vitest';
import { ApiError } from '../../../shared/api/client';
import { vi as viMessages } from '../../../shared/i18n/vi';
import { reportingErrorKey } from '../api/errors';

/** Every code the backend's ReportingErrorCode enum can send. */
const BACKEND_CODES = [
  'REPORTING_DATE_RANGE_TOO_WIDE',
  'REPORTING_INVALID_DATE_RANGE',
  'REPORTING_EXPORT_TOO_LARGE',
  'REPORTING_INVALID_MONTH',
  'REPORTING_UNIT_REQUIRES_COMPANY',
];

function lookup(key: string): unknown {
  return key
    .split('.')
    .reduce<unknown>(
      (node, part) =>
        node && typeof node === 'object' ? (node as Record<string, unknown>)[part] : undefined,
      viMessages,
    );
}

describe('reportingErrorKey', () => {
  it.each(BACKEND_CODES)('gives %s its own Vietnamese message', (code) => {
    const key = reportingErrorKey(new ApiError(400, code));
    expect(key).not.toBe('reporting.errors.failed');
    expect(typeof lookup(key)).toBe('string');
  });

  it('maps 403 and COMMON_FORBIDDEN to forbidden message', () => {
    expect(reportingErrorKey(new ApiError(403, 'ANY'))).toBe('reporting.errors.forbidden');
    expect(reportingErrorKey(new ApiError(400, 'COMMON_FORBIDDEN'))).toBe(
      'reporting.errors.forbidden',
    );
  });

  it('falls back to generic message for unknown error', () => {
    expect(reportingErrorKey(new ApiError(500, 'UNKNOWN_CODE'))).toBe('reporting.errors.failed');
    expect(reportingErrorKey(new Error('network'))).toBe('reporting.errors.failed');
  });
});
