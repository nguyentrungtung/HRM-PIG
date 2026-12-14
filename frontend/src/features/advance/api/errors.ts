import { ApiError } from '../../../shared/api/client';

const ERROR_KEYS: Partial<Record<string, string>> = {
  ADVANCE_NOT_FOUND: 'advance.detail.notFound',
  ADVANCE_INVALID_STATE: 'advance.errors.invalidState',
  ADVANCE_AMOUNT_MISMATCH: 'advance.errors.amountMismatch',
  ADVANCE_RECEIPT_REQUIRED: 'advance.errors.receiptRequired',
  ADVANCE_ASSET_ALREADY_CREATED: 'advance.errors.assetAlreadyCreated',
  DOC_FILE_TOO_LARGE: 'advance.errors.receiptTooLarge',
  DOC_UNSUPPORTED_TYPE: 'advance.errors.receiptInvalidType',
  DOC_EMPTY_FILE: 'advance.errors.receiptInvalidType',
  DOC_VIRUS_DETECTED: 'advance.errors.virus',
  DOC_VIRUS_SCAN_UNAVAILABLE: 'advance.errors.scanner',
  COMMON_CONFLICT: 'advance.errors.conflict',
  COMMON_FORBIDDEN: 'advance.errors.forbidden',
  COMMON_VALIDATION_FAILED: 'advance.errors.validation',
};

/** i18n key of an advance error; unknown failures fall back to the generic message. */
export function advanceErrorKey(error: Error): string {
  if (error instanceof ApiError && error.code) {
    return ERROR_KEYS[error.code] ?? 'advance.errors.failed';
  }
  if (error instanceof ApiError && error.status === 403) {
    return 'advance.errors.forbidden';
  }
  return 'advance.errors.failed';
}

/** Whether the request was refused or the advance is outside the caller's scope. */
export function isAdvanceNoAccess(error: Error | null): boolean {
  return error instanceof ApiError && (error.status === 403 || error.status === 404);
}
