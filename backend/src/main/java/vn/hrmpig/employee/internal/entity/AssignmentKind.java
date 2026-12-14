package vn.hrmpig.employee.internal.entity;

/** Kind of a work-history row (TASK-018). */
public enum AssignmentKind {
  /** The employee's main post; moves the record when it starts. */
  PRIMARY,
  /** A second post held at the same time; recorded only (TASK-018 Q3). */
  CONCURRENT
}
