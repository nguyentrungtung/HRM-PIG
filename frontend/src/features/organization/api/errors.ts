import { ApiError } from '../../../shared/api/client';

const ERROR_KEYS: Partial<Record<string, string>> = {
  ORG_COMPANY_CODE_EXISTS: 'organization.errors.companyCodeExists',
  ORG_COMPANY_PREFIX_EXISTS: 'organization.errors.companyPrefixExists',
  ORG_UNIT_CODE_EXISTS: 'organization.errors.unitCodeExists',
  ORG_UNIT_HAS_EMPLOYEES: 'organization.errors.unitHasEmployees',
  ORG_UNIT_HAS_CHILDREN: 'organization.errors.unitHasChildren',
  ORG_UNIT_INVALID_PARENT: 'organization.errors.invalidParent',
  ORG_UNIT_INVALID_HEAD: 'organization.errors.invalidHead',
  COMMON_CONFLICT: 'organization.errors.conflict',
  COMMON_FORBIDDEN: 'organization.errors.forbidden',
};

/**
 * Someone else saved first (stale `version`, TASK-049 AC1): the open form can never be saved, so the
 * dialog closes and the page shows the message over the reloaded data.
 */
export function isConflict(error: Error): boolean {
  return error instanceof ApiError && error.code === 'COMMON_CONFLICT';
}

/**
 * i18n key + values of an organization error (e.g. employee count of AC6). Anything that is not an
 * {@link ApiError} — a network failure — gets the generic message (TASK-049 AC5).
 */
export function errorMessage(error: Error): { key: string; values: Record<string, unknown> } {
  if (!(error instanceof ApiError)) {
    return { key: 'organization.errors.failed', values: {} };
  }
  return {
    key: (error.code && ERROR_KEYS[error.code]) ?? 'organization.errors.failed',
    values: { count: error.properties.employeeCount },
  };
}
