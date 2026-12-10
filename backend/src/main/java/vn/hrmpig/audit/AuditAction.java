package vn.hrmpig.audit;

/** What happened to the record (BR-20). */
public enum AuditAction {
  /** Sensitive fields were shown in full. */
  VIEW_SENSITIVE,
  /** The record was created. */
  CREATE,
  /** The record was changed. */
  UPDATE
}
