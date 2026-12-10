import { ApiError } from '../../../shared/api/client';

const ERROR_KEYS: Partial<Record<string, string>> = {
  IDENTITY_ROLE_NAME_EXISTS: 'access.errors.roleNameExists',
  IDENTITY_ROLE_IN_USE: 'access.errors.roleInUse',
  IDENTITY_EMAIL_EXISTS: 'access.errors.emailExists',
  IDENTITY_PRIVILEGE_ESCALATION: 'access.errors.escalation',
  IDENTITY_INVALID_ASSIGNMENT: 'access.errors.invalidAssignment',
  COMMON_CONFLICT: 'access.errors.conflict',
  COMMON_FORBIDDEN: 'access.errors.forbidden',
};

/** Someone else saved the role first (stale `version`): the open form cannot be saved any more. */
export function isConflict(error: Error): boolean {
  return error instanceof ApiError && error.code === 'COMMON_CONFLICT';
}

/** i18n key + values of an access error (holders of a role in use, US-08 AC3). */
export function errorMessage(error: Error): { key: string; values: Record<string, unknown> } {
  if (!(error instanceof ApiError)) {
    return { key: 'access.errors.failed', values: {} };
  }
  const accounts = error.properties.accounts;
  return {
    key: (error.code && ERROR_KEYS[error.code]) ?? 'access.errors.failed',
    values: { accounts: Array.isArray(accounts) ? accounts.join(', ') : '' },
  };
}
