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
}
