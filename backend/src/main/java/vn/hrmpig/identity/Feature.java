package vn.hrmpig.identity;

/** Function groups a role grants actions on (BR-02). Authority = {@code FEATURE:ACTION}. */
public enum Feature {
  /** Companies and unit trees. */
  ORGANIZATION,
  /** Employee records. */
  EMPLOYEES,
  /** Requests (leave, overtime, business trips …) and their approval. */
  REQUESTS,
  /** Request types and their approval routes (US-11, US-12; TASK-026). */
  REQUEST_TYPES,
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
  /** Access and change audit logs (US-51, BR-42). */
  AUDIT_LOGS,
  /** Users, roles and permissions (US-08, US-09). */
  USERS,
  /** Company assets, their labels, holders and history (US-37, US-39; TASK-060). */
  ASSETS,
  /** Purchasing advances and settlements (US-54, US-55; TASK-061). */
  ADVANCES,
  /** Company and personal calendars, auto-events and reminders (US-44, US-45; TASK-069). */
  CALENDAR,
  /** Onboarding and offboarding checklist templates and checklists (US-46, US-47; TASK-072). */
  ONBOARDING,
  /**
   * Incoming and outgoing correspondence registers, routing and numbering (US-42, US-43; TASK-071).
   */
  CORRESPONDENCE,
  /** Re-identification of pseudonymized records and privacy retention rules (US-52, BR-43). */
  PRIVACY
}
