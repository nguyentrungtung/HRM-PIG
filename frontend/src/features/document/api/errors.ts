import { ApiError } from '../../../shared/api/client';

const ERROR_KEYS: Partial<Record<string, string>> = {
  DOC_EMPTY_FILE: 'document.errors.emptyFile',
  DOC_FILE_TOO_LARGE: 'document.errors.fileTooLarge',
  DOC_UNSUPPORTED_TYPE: 'document.errors.unsupportedType',
  DOC_VIRUS_DETECTED: 'document.errors.virusDetected',
  DOC_VIRUS_SCAN_UNAVAILABLE: 'document.errors.scannerUnavailable',
  DOC_SENSITIVE_FORBIDDEN: 'document.errors.sensitiveForbidden',
  DOC_EXPIRY_REQUIRED: 'document.errors.expiryRequired',
  DOC_INVALID_DATES: 'document.errors.invalidDates',
  DOC_TYPE_CODE_TAKEN: 'document.errors.typeCodeTaken',
  DOC_TYPE_IN_USE: 'document.errors.typeInUse',
  COMMON_CONFLICT: 'document.errors.conflict',
  COMMON_FORBIDDEN: 'document.errors.forbidden',
};

/** i18n key of a document error; unknown failures get the generic message. */
export function errorKey(error: Error): string {
  if (error instanceof ApiError && error.code) {
    return ERROR_KEYS[error.code] ?? 'document.errors.failed';
  }
  return 'document.errors.failed';
}
