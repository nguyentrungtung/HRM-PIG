import { describe, expect, it } from 'vitest';
import { ApiError } from '../../../shared/api/client';
import { isFormulaSetNotFound, payrollErrorKey, payrollErrorValues } from '../api/errors';

const BACKEND_CODES = [
  'PAYROLL_FORMULA_SYNTAX_ERROR',
  'PAYROLL_FORMULA_UNKNOWN_FUNCTION',
  'PAYROLL_FORMULA_UNKNOWN_VARIABLE',
  'PAYROLL_FORMULA_CYCLE',
  'PAYROLL_FORMULA_DUPLICATE_CODE',
  'PAYROLL_FORMULA_RESERVED_CODE',
  'PAYROLL_FORMULA_SET_EMPTY',
  'PAYROLL_FORMULA_SET_TOO_LARGE',
  'PAYROLL_FORMULA_OVERFLOW',
  'PAYROLL_DIVISION_BY_ZERO',
  'PAYROLL_FORMULA_SET_NOT_FOUND',
  'PAYROLL_TAX_BRACKET_OVERLAP',
  'PAYROLL_TAX_BRACKET_GAP',
  'PAYROLL_TAX_BRACKET_INVALID',
  'PAYROLL_TAX_TABLE_MISSING',
  'PAYROLL_TAX_TABLE_DUPLICATE_DATE',
  'PAYROLL_TAX_TABLE_NOT_FOUND',
  'PAYROLL_SALARY_NOT_FOUND',
  'PAYROLL_SALARY_EFFECTIVE_DATE_EXISTS',
  'PAYROLL_EMPLOYEE_OUT_OF_SCOPE',
  'PAYROLL_TIMESHEET_NOT_CLOSED',
  'PAYROLL_RUN_ALREADY_EXISTS',
  'PAYROLL_RUN_NOT_FOUND',
  'PAYROLL_RUN_INVALID_STATE',
  'PAYROLL_RUN_CALCULATING',
  'PAYROLL_RUN_NOT_READY',
  'PAYROLL_RUN_EMPTY',
  'PAYROLL_RUN_NOT_CLOSED',
  'PAYROLL_REOPEN_REASON_REQUIRED',
  'PAYROLL_APPROVAL_ROUTE_NOT_CONFIGURED',
  'PAYROLL_PAYSLIP_NOT_FOUND',
  'PAYROLL_BANK_TEMPLATE_NOT_FOUND',
  'PAYROLL_BANK_TEMPLATE_DUPLICATE_NAME',
  'PAYROLL_BANK_TEMPLATE_INVALID',
] as const;

describe('payrollErrorKey', () => {
  it.each(BACKEND_CODES)('maps backend error code %s to a specific i18n key', (code) => {
    const key = payrollErrorKey(new ApiError(422, code));
    expect(key).not.toBe('payroll.errors.failed');
    expect(key).toMatch(/^payroll\.errors\./);
  });

  it('maps 403 without code to forbidden and unknown errors to fallback', () => {
    expect(payrollErrorKey(new ApiError(403, undefined))).toBe('payroll.errors.forbidden');
    expect(payrollErrorKey(new Error('boom'))).toBe('payroll.errors.failed');
  });

  it('extracts interpolation values and detects 404 formula set not found', () => {
    const err = new ApiError(422, 'PAYROLL_FORMULA_CYCLE', {
      cycle: ['a', 'b', 'a'],
      itemCode: 'a',
    });
    expect(payrollErrorValues(err)).toEqual({ cycle: 'a → b → a', itemCode: 'a' });
    expect(payrollErrorValues(new Error('plain'))).toEqual({});
    expect(isFormulaSetNotFound(new ApiError(404, undefined))).toBe(true);
    expect(isFormulaSetNotFound(new ApiError(500, undefined))).toBe(false);
  });
});
