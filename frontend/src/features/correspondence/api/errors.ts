import { ApiError } from '../../../shared/api/client';

/** Every backend `CorrespondenceErrorCode` plus relayed document, workflow, and common codes. */
export const CORRESPONDENCE_ERROR_KEYS: Readonly<Record<string, string>> = {
  COR_REGISTER_NOT_FOUND: 'correspondence.errors.registerNotFound',
  COR_LETTER_NOT_FOUND: 'correspondence.errors.letterNotFound',
  COR_ASSIGNMENT_NOT_FOUND: 'correspondence.errors.assignmentNotFound',
  COR_ATTACHMENT_NOT_FOUND: 'correspondence.errors.attachmentNotFound',
  COR_REGISTER_NAME_EXISTS: 'correspondence.errors.registerNameExists',
  COR_INVALID_STATE: 'correspondence.errors.invalidState',
  COR_REGISTER_DIRECTION_MISMATCH: 'correspondence.errors.registerDirectionMismatch',
  COR_REGISTER_INACTIVE: 'correspondence.errors.registerInactive',
  COR_APPROVAL_ROUTE_NOT_CONFIGURED: 'correspondence.errors.approvalRouteNotConfigured',
  COR_INVALID_ASSIGNEE: 'correspondence.errors.invalidAssignee',
  COR_INVALID_AUTHOR: 'correspondence.errors.invalidAuthor',
  COR_SCAN_REQUIRED: 'correspondence.errors.scanRequired',
  COR_EMPTY_FILE: 'correspondence.errors.emptyFile',
  COR_FILE_TOO_LARGE: 'correspondence.errors.fileTooLarge',
  COR_ATTACHMENT_READ_FAILED: 'correspondence.errors.attachmentReadFailed',
  COR_INVALID_PAGE: 'correspondence.errors.invalidPage',
  DOC_EMPTY_FILE: 'correspondence.errors.emptyFile',
  DOC_FILE_TOO_LARGE: 'correspondence.errors.fileTooLarge',
  DOC_UNSUPPORTED_TYPE: 'correspondence.errors.unsupportedType',
  DOC_VIRUS_DETECTED: 'correspondence.errors.virus',
  DOC_VIRUS_SCAN_UNAVAILABLE: 'correspondence.errors.scanner',
  WORKFLOW_TYPE_INACTIVE: 'correspondence.errors.typeInactive',
  WORKFLOW_NO_APPROVER: 'correspondence.errors.noApprover',
  COMMON_CONFLICT: 'correspondence.errors.conflict',
  COMMON_FORBIDDEN: 'correspondence.errors.forbidden',
  COMMON_VALIDATION_FAILED: 'correspondence.errors.validation',
};

/** Resolves an error into its correspondence i18n key. */
export function correspondenceErrorKey(error: Error): string {
  if (error instanceof ApiError && error.code) {
    return CORRESPONDENCE_ERROR_KEYS[error.code] ?? 'correspondence.errors.failed';
  }
  if (error instanceof ApiError && error.status === 403) {
    return 'correspondence.errors.forbidden';
  }
  return 'correspondence.errors.failed';
}

/** Whether the error is a 403 or 404 access boundary. */
export function isCorrespondenceNoAccess(error: Error | null): boolean {
  return error instanceof ApiError && (error.status === 403 || error.status === 404);
}
