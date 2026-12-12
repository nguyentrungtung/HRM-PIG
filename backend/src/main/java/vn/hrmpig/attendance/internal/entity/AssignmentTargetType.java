package vn.hrmpig.attendance.internal.entity;

/** Target of a shift assignment (US-19, BR-14). */
public enum AssignmentTargetType {
  /** Applies to an organization unit and its sub-units unless overridden. */
  UNIT,
  /** Applies to a single employee, overriding unit assignments. */
  EMPLOYEE
}
