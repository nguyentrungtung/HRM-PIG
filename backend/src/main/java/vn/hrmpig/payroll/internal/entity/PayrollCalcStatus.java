package vn.hrmpig.payroll.internal.entity;

/** Async calculation job state of a payroll run processed via {@code jobs:payroll} (ADR-0005). */
public enum PayrollCalcStatus {
  PENDING,
  CALCULATING,
  READY,
  FAILED
}
