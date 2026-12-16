package vn.hrmpig.payroll.internal.entity;

/** Classification of a payroll formula item (BR-26, US-30). */
public enum FormulaItemKind {
  /** Taxable earning. */
  TAXABLE_INCOME,
  /** Non-taxable allowance or earning. */
  NON_TAXABLE_INCOME,
  /** Deduction from income. */
  DEDUCTION
}
