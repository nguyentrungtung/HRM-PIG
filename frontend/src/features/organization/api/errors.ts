import type { ApiError } from '../../../shared/api/client';

const ERROR_KEYS: Partial<Record<string, string>> = {
  ORG_COMPANY_CODE_EXISTS: 'organization.errors.companyCodeExists',
  ORG_COMPANY_PREFIX_EXISTS: 'organization.errors.companyPrefixExists',
  ORG_UNIT_CODE_EXISTS: 'organization.errors.unitCodeExists',
  ORG_UNIT_HAS_EMPLOYEES: 'organization.errors.unitHasEmployees',
  ORG_UNIT_HAS_CHILDREN: 'organization.errors.unitHasChildren',
  ORG_UNIT_INVALID_PARENT: 'organization.errors.invalidParent',
  COMMON_FORBIDDEN: 'organization.errors.forbidden',
};

/** i18n key + values of an organization error (e.g. employee count of AC6). */
export function errorMessage(error: ApiError): { key: string; values: Record<string, unknown> } {
  return {
    key: (error.code && ERROR_KEYS[error.code]) ?? 'organization.errors.failed',
    values: { count: error.properties.employeeCount },
  };
}
