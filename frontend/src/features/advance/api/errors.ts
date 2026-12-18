import { ApiError } from '../../../shared/api/client';

/** Every `code` of the backend's AdvanceErrorCode plus the document and common codes it relays. */
const ERROR_KEYS: Partial<Record<string, string>> = {
  ADVANCE_NOT_FOUND: 'advance.detail.notFound',
  ADVANCE_LINE_NOT_FOUND: 'advance.errors.lineNotFound',
  ADVANCE_RECEIPT_NOT_FOUND: 'advance.errors.receiptNotFound',
  ADVANCE_CANNOT_CANCEL: 'advance.errors.cannotCancel',
  ADVANCE_INVALID_STATE: 'advance.errors.invalidState',
  ADVANCE_LINE_ASSET_EXISTS: 'advance.errors.assetAlreadyCreated',
  ADVANCE_RECEIPT_OR_REASON_REQUIRED: 'advance.errors.receiptOrReasonRequired',
  ADVANCE_INVALID_EMPLOYEE: 'advance.errors.notEmployee',
  ADVANCE_INVALID_RECEIPT: 'advance.errors.invalidReceipt',
  ADVANCE_RECEIPT_TOO_LARGE: 'advance.errors.receiptTooLarge',
  ADVANCE_SETTLEMENT_METHOD_REQUIRED: 'advance.errors.settlementMethodRequired',
  ADVANCE_INVALID_PAGE: 'advance.errors.invalidPage',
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
