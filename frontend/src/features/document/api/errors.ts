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
  DOC_FOLDER_NOT_FOUND: 'document.errors.folderNotFound',
  DOC_FOLDER_FORBIDDEN: 'document.errors.folderForbidden',
  DOC_FOLDER_EXISTS: 'document.errors.folderExists',
  DOC_FOLDER_CYCLE: 'document.errors.folderCycle',
  DOC_FOLDER_NOT_EMPTY: 'document.errors.folderNotEmpty',
  DOC_INVALID_ACL_TARGET: 'document.errors.invalidAclTarget',
  DOC_VERSION_NOT_FOUND: 'document.errors.versionNotFound',
  DOC_NOT_IN_TRASH: 'document.errors.notInTrash',
  DOC_ALREADY_IN_TRASH: 'document.errors.alreadyInTrash',
  DOC_RETENTION_RESTRICTED: 'document.errors.retentionRestricted',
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
