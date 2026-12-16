package vn.hrmpig.audit;

/** What happened to the record (BR-20, TASK-025). */
public enum AuditAction {
  /** Sensitive fields were shown in full. */
  VIEW_SENSITIVE,
  /** The record was created. */
  CREATE,
  /** The record was changed. */
  UPDATE,
  /** The record was deleted. */
  DELETE,
  /** Audit logs or reports were viewed. */
  VIEW,
  /** Data or reports were exported. */
  EXPORT
}
