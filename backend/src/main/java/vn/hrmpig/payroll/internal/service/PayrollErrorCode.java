package vn.hrmpig.payroll.internal.service;

import org.springframework.http.HttpStatus;
import vn.hrmpig.shared.ErrorCode;

/** Error codes of the payroll module (BR-26, BR-27, BR-28). */
public enum PayrollErrorCode implements ErrorCode {
  FORMULA_SYNTAX_ERROR(HttpStatus.UNPROCESSABLE_CONTENT),
  FORMULA_UNKNOWN_FUNCTION(HttpStatus.UNPROCESSABLE_CONTENT),
  FORMULA_UNKNOWN_VARIABLE(HttpStatus.UNPROCESSABLE_CONTENT),
  FORMULA_CYCLE(HttpStatus.UNPROCESSABLE_CONTENT),
  FORMULA_DUPLICATE_CODE(HttpStatus.UNPROCESSABLE_CONTENT),
  FORMULA_RESERVED_CODE(HttpStatus.UNPROCESSABLE_CONTENT),
  FORMULA_SET_EMPTY(HttpStatus.UNPROCESSABLE_CONTENT),
  FORMULA_SET_TOO_LARGE(HttpStatus.UNPROCESSABLE_CONTENT),
  FORMULA_OVERFLOW(HttpStatus.UNPROCESSABLE_CONTENT),
  DIVISION_BY_ZERO(HttpStatus.UNPROCESSABLE_CONTENT),
  FORMULA_SET_NOT_FOUND(HttpStatus.NOT_FOUND),
  TAX_BRACKET_OVERLAP(HttpStatus.UNPROCESSABLE_CONTENT),
  TAX_BRACKET_GAP(HttpStatus.UNPROCESSABLE_CONTENT),
  TAX_BRACKET_INVALID(HttpStatus.UNPROCESSABLE_CONTENT),
  TAX_TABLE_MISSING(HttpStatus.UNPROCESSABLE_CONTENT),
  TAX_TABLE_DUPLICATE_DATE(HttpStatus.CONFLICT),
  TAX_TABLE_NOT_FOUND(HttpStatus.NOT_FOUND),
  SALARY_NOT_FOUND(HttpStatus.NOT_FOUND),
  SALARY_EFFECTIVE_DATE_EXISTS(HttpStatus.CONFLICT),
  EMPLOYEE_OUT_OF_SCOPE(HttpStatus.FORBIDDEN);

  private final HttpStatus status;

  PayrollErrorCode(HttpStatus status) {
    this.status = status;
  }

  @Override
  public String code() {
    return "PAYROLL_" + name();
  }

  @Override
  public HttpStatus status() {
    return status;
  }
}
