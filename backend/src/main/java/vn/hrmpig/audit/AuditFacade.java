package vn.hrmpig.audit;

/** Writes the audit log (BR-20). Entries cannot be changed or removed afterwards. */
public interface AuditFacade {

  /**
   * Adds {@code entry} in the caller's transaction, so it is kept exactly when the caller's work
   * is. The group comes from the current tenant.
   *
   * @param entry what to log
   */
  void record(AuditEntry entry);
}
