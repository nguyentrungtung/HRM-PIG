package vn.hrmpig.identity;

/** Function groups a role grants actions on (BR-02). Authority = {@code FEATURE:ACTION}. */
public enum Feature {
  /** Companies and unit trees. */
  ORGANIZATION,
  /** Employee records. */
  EMPLOYEES,
  /** Requests (leave, overtime, business trips …) and their approval. */
  REQUESTS,
  /** Attendance records. */
  ATTENDANCE,
  /** Monthly timesheets. */
  TIMESHEETS,
  /** Payroll. */
  PAYROLL,
  /** Employee documents. */
  DOCUMENTS,
  /** Internal announcements. */
  ANNOUNCEMENTS,
  /** Reports. */
  REPORTS,
  /** Users, roles and permissions (US-08, US-09). */
  USERS
}
