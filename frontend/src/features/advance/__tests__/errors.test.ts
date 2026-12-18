import { describe, expect, it } from 'vitest';
import { ApiError } from '../../../shared/api/client';
import { vi as viMessages } from '../../../shared/i18n/vi';
import { advanceErrorKey } from '../api/errors';

/** Every code the backend's AdvanceErrorCode can send (TASK-065 AC1). */
const BACKEND_CODES = [
  'ADVANCE_NOT_FOUND',
  'ADVANCE_LINE_NOT_FOUND',
  'ADVANCE_RECEIPT_NOT_FOUND',
  'ADVANCE_CANNOT_CANCEL',
  'ADVANCE_INVALID_STATE',
  'ADVANCE_LINE_ASSET_EXISTS',
  'ADVANCE_RECEIPT_OR_REASON_REQUIRED',
  'ADVANCE_INVALID_EMPLOYEE',
  'ADVANCE_INVALID_RECEIPT',
  'ADVANCE_RECEIPT_TOO_LARGE',
  'ADVANCE_SETTLEMENT_METHOD_REQUIRED',
  'ADVANCE_INVALID_PAGE',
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

describe('advanceErrorKey (TASK-065)', () => {
  it.each(BACKEND_CODES)('gives %s its own Vietnamese message', (code) => {
    const key = advanceErrorKey(new ApiError(422, code));
    expect(key).not.toBe('advance.errors.failed');
    expect(typeof lookup(key)).toBe('string');
  });

  it('explains why a non-employee cannot ask for an advance', () => {
    const key = advanceErrorKey(new ApiError(422, 'ADVANCE_INVALID_EMPLOYEE'));
    expect(lookup(key)).toBe(
      'Tài khoản của bạn chưa gắn với hồ sơ nhân viên đang làm việc tại công ty này nên không thể đề nghị tạm ứng',
    );
  });

  it('falls back to the generic message for an unknown code', () => {
    expect(advanceErrorKey(new ApiError(500, 'SOMETHING_ELSE'))).toBe('advance.errors.failed');
    expect(advanceErrorKey(new Error('network'))).toBe('advance.errors.failed');
  });
});
