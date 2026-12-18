package vn.hrmpig.payroll.internal.entity;

/** Lifecycle state of a monthly payroll run (BR-29, US-34, US-35). */
public enum PayrollRunStatus {
  DRAFT,
  PENDING_APPROVAL,
  APPROVED,
  CLOSED
}
