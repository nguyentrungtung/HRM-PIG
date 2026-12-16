import { describe, expect, it } from 'vitest';
import { ApiError } from '../../../shared/api/client';
import { vi as viMessages } from '../../../shared/i18n/vi';
import { errorMessage } from '../api/errors';

const ACCESS_BACKEND_CODES = [
  'IDENTITY_ROLE_NAME_EXISTS',
  'IDENTITY_ROLE_IN_USE',
  'IDENTITY_EMAIL_EXISTS',
  'IDENTITY_PRIVILEGE_ESCALATION',
  'IDENTITY_INVALID_ASSIGNMENT',
] as const;

function lookup(key: string): unknown {
  return key
    .split('.')
    .reduce<unknown>(
      (node, part) =>
        node && typeof node === 'object' ? (node as Record<string, unknown>)[part] : undefined,
      viMessages,
    );
}

describe('access error code mapping', () => {
  it.each(ACCESS_BACKEND_CODES)('maps %s to a Vietnamese message', (code) => {
    const msg = errorMessage(new ApiError(403, code));
    expect(msg.key).not.toBe('access.errors.failed');
    expect(typeof lookup(msg.key)).toBe('string');
  });
});
