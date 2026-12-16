import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { describe, expect, it } from 'vitest';
import { ApiError } from '../../../shared/api/client';
import { en as enMessages } from '../../../shared/i18n/en';
import { vi as viMessages } from '../../../shared/i18n/vi';
import { correspondenceErrorKey } from '../api/errors';

const ENUM_FILE = resolve(
  __dirname,
  '../../../../../backend/src/main/java/vn/hrmpig/correspondence/internal/service/CorrespondenceErrorCode.java',
);

function extractBackendErrorCodes(): string[] {
  const source = readFileSync(ENUM_FILE, 'utf8');
  return [...source.matchAll(/\b(COR_[A-Z0-9_]+)\s*\(/g)].map((m) => m[1] ?? '').filter(Boolean);
}

function lookup(tree: unknown, key: string): unknown {
  return key
    .split('.')
    .reduce<unknown>(
      (node, part) =>
        node && typeof node === 'object' ? (node as Record<string, unknown>)[part] : undefined,
      tree,
    );
}

describe('correspondenceErrorKey', () => {
  const backendCodes = extractBackendErrorCodes();

  it('finds all backend CorrespondenceErrorCode entries', () => {
    expect(backendCodes.length).toBeGreaterThanOrEqual(16);
  });

  it.each(backendCodes)('maps backend code %s to Vietnamese and English messages', (code) => {
    const key = correspondenceErrorKey(new ApiError(422, code));
    expect(key).not.toBe('correspondence.errors.failed');
    expect(typeof lookup(viMessages, key)).toBe('string');
    expect(typeof lookup(enMessages, key)).toBe('string');
  });

  it('maps relayed document, workflow, and common error codes', () => {
    for (const code of [
      'DOC_EMPTY_FILE',
      'DOC_FILE_TOO_LARGE',
      'DOC_UNSUPPORTED_TYPE',
      'DOC_VIRUS_DETECTED',
      'DOC_VIRUS_SCAN_UNAVAILABLE',
      'WORKFLOW_TYPE_INACTIVE',
      'WORKFLOW_NO_APPROVER',
      'COMMON_CONFLICT',
      'COMMON_FORBIDDEN',
      'COMMON_VALIDATION_FAILED',
    ]) {
      const key = correspondenceErrorKey(new ApiError(400, code));
      expect(key).not.toBe('correspondence.errors.failed');
      expect(typeof lookup(viMessages, key)).toBe('string');
    }
  });

  it('falls back gracefully for unknown errors and raw 403 status', () => {
    expect(correspondenceErrorKey(new ApiError(403, undefined))).toBe(
      'correspondence.errors.forbidden',
    );
    expect(correspondenceErrorKey(new ApiError(500, 'UNKNOWN_CODE'))).toBe(
      'correspondence.errors.failed',
    );
    expect(correspondenceErrorKey(new Error('network'))).toBe('correspondence.errors.failed');
  });
});
