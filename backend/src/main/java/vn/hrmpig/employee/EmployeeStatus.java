package vn.hrmpig.employee;

/**
 * Working state of an employee record. An employee becomes TERMINATED the day after the last
 * working day (TASK-023).
 */
public enum EmployeeStatus {
  /** Đang làm việc. */
  ACTIVE,
  /** Đã nghỉ việc. */
  TERMINATED
}
