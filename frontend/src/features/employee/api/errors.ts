import { ApiError } from '../../../shared/api/client';

const ERROR_KEYS: Partial<Record<string, string>> = {
  EMPLOYEE_NATIONAL_ID_EXISTS: 'employee.errors.nationalIdExists',
  EMPLOYEE_EMAIL_EXISTS: 'employee.errors.emailExists',
  EMPLOYEE_ATTENDANCE_CODE_EXISTS: 'employee.errors.attendanceCodeExists',
  EMPLOYEE_ACCOUNT_LINKED: 'employee.errors.accountLinked',
  EMPLOYEE_INVALID_UNIT: 'employee.errors.invalidUnit',
  EMPLOYEE_COMPANY_CHANGE: 'employee.errors.companyChange',
  EMPLOYEE_INVALID_MANAGER: 'employee.errors.invalidManager',
  EMPLOYEE_PROFILE_NOT_LINKED: 'employee.errors.notLinked',
  EMPLOYEE_CONTRACT_OVERLAP: 'employee.errors.contractOverlap',
  EMPLOYEE_CONTRACT_NUMBER_EXISTS: 'employee.errors.contractNumberExists',
  EMPLOYEE_CONTRACT_SCAN: 'employee.errors.contractScan',
  EMPLOYEE_CONTRACT_TERMINATION: 'employee.errors.contractTermination',
  EMPLOYEE_IMPORT_FILE: 'employee.errors.importFile',
  EMPLOYEE_IMPORT_COLUMNS: 'employee.errors.importColumns',
  EMPLOYEE_CUSTOM_VALUE: 'employee.errors.customValue',
  EMPLOYEE_CUSTOM_FIELD_EXISTS: 'employee.errors.customFieldExists',
  EMPLOYEE_CUSTOM_FIELD: 'employee.errors.customField',
  EMPLOYEE_ASSIGNMENT_COMPANY: 'employee.errors.assignmentCompany',
  EMPLOYEE_ASSIGNMENT: 'employee.errors.assignment',
  EMPLOYEE_TRANSFER_DATE: 'employee.errors.transferDate',
  EMPLOYEE_TRANSFER_PENDING: 'employee.errors.transferPending',
  EMPLOYEE_TRANSFER_REQUIRED: 'employee.errors.transferRequired',
  EMPLOYEE_LEAVING_INVALID: 'employee.leaving.beforeHire',
  EMPLOYEE_LEAVING_NOT_CANCELLABLE: 'employee.errors.alreadyLeft',
  EMPLOYEE_PSEUDONYMIZED: 'employee.errors.pseudonymized',
  COMMON_CONFLICT: 'employee.errors.conflict',
  COMMON_FORBIDDEN: 'employee.errors.forbidden',
  COMMON_NOT_FOUND: 'employee.errors.notFound',
  COMMON_VALIDATION_FAILED: 'employee.errors.invalid',
};

/** i18n key of a failed employee call. */
export function errorKey(error: Error): string {
  const code = error instanceof ApiError ? error.code : undefined;
  return (code ? ERROR_KEYS[code] : undefined) ?? 'employee.errors.failed';
}

/** Server field errors (400) as `{ field, message }`, to show on the form fields. */
export function fieldErrors(error: Error): { field: string; message: string }[] {
  if (!(error instanceof ApiError) || !Array.isArray(error.properties.errors)) {
    return [];
  }
  return (error.properties.errors as { field?: unknown; message?: unknown }[]).flatMap((e) =>
    typeof e.field === 'string'
      ? [{ field: e.field, message: typeof e.message === 'string' ? e.message : '' }]
      : [],
  );
}

/** True when the caller's account has no employee record. */
export function isNotLinked(error: Error | null): boolean {
  return error instanceof ApiError && error.code === 'EMPLOYEE_PROFILE_NOT_LINKED';
}
