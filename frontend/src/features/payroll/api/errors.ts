import { ApiError } from '../../../shared/api/client';

const ERROR_KEYS: Partial<Record<string, string>> = {
  PAYROLL_FORMULA_SYNTAX_ERROR: 'payroll.errors.syntax',
  PAYROLL_FORMULA_UNKNOWN_FUNCTION: 'payroll.errors.unknownFunction',
  PAYROLL_FORMULA_UNKNOWN_VARIABLE: 'payroll.errors.unknownVariable',
  PAYROLL_FORMULA_CYCLE: 'payroll.errors.cycle',
  PAYROLL_FORMULA_DUPLICATE_CODE: 'payroll.errors.duplicateCode',
  PAYROLL_FORMULA_RESERVED_CODE: 'payroll.errors.reservedCode',
  PAYROLL_FORMULA_SET_EMPTY: 'payroll.errors.emptySet',
  PAYROLL_FORMULA_SET_TOO_LARGE: 'payroll.errors.tooLarge',
  PAYROLL_DIVISION_BY_ZERO: 'payroll.errors.divisionByZero',
  PAYROLL_FORMULA_OVERFLOW: 'payroll.errors.overflow',
  PAYROLL_FORMULA_SET_NOT_FOUND: 'payroll.errors.formulaNotFound',
  PAYROLL_TAX_BRACKET_OVERLAP: 'payroll.errors.bracketOverlap',
  PAYROLL_TAX_BRACKET_GAP: 'payroll.errors.bracketGap',
  PAYROLL_TAX_BRACKET_INVALID: 'payroll.errors.bracketInvalid',
  PAYROLL_TAX_TABLE_MISSING: 'payroll.errors.tableMissing',
  PAYROLL_TAX_TABLE_DUPLICATE_DATE: 'payroll.errors.duplicateDate',
  PAYROLL_TAX_TABLE_NOT_FOUND: 'payroll.errors.tableNotFound',
  PAYROLL_SALARY_NOT_FOUND: 'payroll.errors.salaryNotFound',
  PAYROLL_SALARY_EFFECTIVE_DATE_EXISTS: 'payroll.errors.salaryDuplicateDate',
  PAYROLL_EMPLOYEE_OUT_OF_SCOPE: 'payroll.errors.employeeOutOfScope',
  PAYROLL_TIMESHEET_NOT_CLOSED: 'payroll.errors.timesheetNotClosed',
  PAYROLL_RUN_ALREADY_EXISTS: 'payroll.errors.runAlreadyExists',
  PAYROLL_RUN_NOT_FOUND: 'payroll.errors.runNotFound',
  PAYROLL_RUN_INVALID_STATE: 'payroll.errors.runInvalidState',
  PAYROLL_RUN_CALCULATING: 'payroll.errors.runCalculating',
  PAYROLL_RUN_NOT_READY: 'payroll.errors.runNotReady',
  PAYROLL_RUN_EMPTY: 'payroll.errors.runEmpty',
  PAYROLL_RUN_NOT_CLOSED: 'payroll.errors.runNotClosed',
  PAYROLL_REOPEN_REASON_REQUIRED: 'payroll.errors.reopenReasonRequired',
  PAYROLL_APPROVAL_ROUTE_NOT_CONFIGURED: 'payroll.errors.approvalRouteNotConfigured',
  PAYROLL_PAYSLIP_NOT_FOUND: 'payroll.errors.payslipNotFound',
  PAYROLL_BANK_TEMPLATE_NOT_FOUND: 'payroll.errors.bankTemplateNotFound',
  PAYROLL_BANK_TEMPLATE_DUPLICATE_NAME: 'payroll.errors.bankTemplateDuplicateName',
  PAYROLL_BANK_TEMPLATE_INVALID: 'payroll.errors.bankTemplateInvalid',
  COMMON_CONFLICT: 'payroll.errors.conflict',
  COMMON_FORBIDDEN: 'payroll.errors.forbidden',
  COMMON_VALIDATION_FAILED: 'payroll.errors.validation',
};

/** i18n key for a payroll API error. */
export function payrollErrorKey(error: Error): string {
  if (error instanceof ApiError && error.code) {
    return ERROR_KEYS[error.code] ?? 'payroll.errors.failed';
  }
  if (error instanceof ApiError && error.status === 403) {
    return 'payroll.errors.forbidden';
  }
  return 'payroll.errors.failed';
}

/** Extracts interpolation values (itemCode, variable, offsets, cycle) from RFC 9457 properties. */
export function payrollErrorValues(error: Error): Record<string, string | number> {
  if (!(error instanceof ApiError)) {
    return {};
  }
  const out: Record<string, string | number> = {};
  for (const [key, val] of Object.entries(error.properties)) {
    if (key === 'cycle' && Array.isArray(val)) {
      out.cycle = val.map(String).join(' → ');
    } else if (typeof val === 'string' || typeof val === 'number') {
      out[key] = val;
    }
  }
  return out;
}

/** True when the error represents an unconfigured active formula set (404). */
export function isFormulaSetNotFound(error: Error | null): boolean {
  return error instanceof ApiError && error.status === 404;
}
