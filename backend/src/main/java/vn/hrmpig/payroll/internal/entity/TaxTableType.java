package vn.hrmpig.payroll.internal.entity;

/** Kind of effective-dated statutory payroll table (BR-28, US-32). */
public enum TaxTableType {
  /** Employee social/health/unemployment insurance rates and caps. */
  INSURANCE,
  /** Progressive personal income tax brackets. */
  PIT_BRACKET,
  /** Personal and dependent tax deductions. */
  FAMILY_DEDUCTION
}
