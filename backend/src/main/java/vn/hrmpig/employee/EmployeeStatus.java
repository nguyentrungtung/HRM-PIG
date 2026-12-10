package vn.hrmpig.employee;

/** Working state of an employee record. Leaving (TERMINATED) is handled in TASK-023. */
public enum EmployeeStatus {
  /** Đang làm việc. */
  ACTIVE,
  /** Đã nghỉ việc. */
  TERMINATED
}
