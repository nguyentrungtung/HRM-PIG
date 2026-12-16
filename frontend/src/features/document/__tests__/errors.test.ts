import { describe, expect, it } from 'vitest';
import { ApiError } from '../../../shared/api/client';
import { vi as viMessages } from '../../../shared/i18n/vi';
import { errorKey } from '../api/errors';

const DOCUMENT_BACKEND_CODES = [
  'DOC_EMPTY_FILE',
  'DOC_FILE_TOO_LARGE',
  'DOC_UNSUPPORTED_TYPE',
  'DOC_VIRUS_DETECTED',
  'DOC_VIRUS_SCAN_UNAVAILABLE',
  'DOC_SENSITIVE_FORBIDDEN',
  'DOC_EXPIRY_REQUIRED',
  'DOC_INVALID_DATES',
  'DOC_TYPE_CODE_TAKEN',
  'DOC_TYPE_IN_USE',
  'DOC_FOLDER_NOT_FOUND',
  'DOC_FOLDER_FORBIDDEN',
  'DOC_FOLDER_EXISTS',
  'DOC_FOLDER_CYCLE',
  'DOC_FOLDER_NOT_EMPTY',
  'DOC_INVALID_ACL_TARGET',
  'DOC_VERSION_NOT_FOUND',
  'DOC_NOT_IN_TRASH',
  'DOC_ALREADY_IN_TRASH',
  'DOC_RETENTION_RESTRICTED',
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

describe('document error code mapping', () => {
  it.each(DOCUMENT_BACKEND_CODES)('maps %s to a Vietnamese message', (code) => {
    const key = errorKey(new ApiError(403, code));
    expect(key).not.toBe('document.errors.failed');
    expect(typeof lookup(key)).toBe('string');
  });
});
