package vn.hrmpig.document;

import java.util.UUID;

/** Public API exposed by the document module to downstream modules. */
public interface DocumentFacade {

  /**
   * Ensures the default document type catalog exists for a company (idempotent).
   *
   * @param groupId tenant group
   * @param companyId target company
   */
  void ensureDefaultTypes(UUID groupId, UUID companyId);

  /**
   * Whether a stored employee document belongs to {@code employeeId} (TASK-021 contract scans).
   *
   * @param documentId employee document id
   * @param employeeId employee record id
   * @return true when the caller can see the document and it is that employee's
   */
  boolean belongsTo(UUID documentId, UUID employeeId);
}
