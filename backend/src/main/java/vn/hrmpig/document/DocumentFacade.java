package vn.hrmpig.document;

import java.time.LocalDate;
import java.util.List;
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

  /**
   * Lists documents of active employees in {@code companyId} expiring in {@code [from, to]}
   * (BR-36).
   *
   * @param companyId target company
   * @param from first date
   * @param to last date
   * @return expiring documents sorted by expiry date
   */
  List<ExpiringDocumentItem> documentsExpiringBetween(UUID companyId, LocalDate from, LocalDate to);

  /**
   * Read-only summary of expiring documents across companies within caller permissions and data
   * scope, masking sensitive file names when {@code SENSITIVE:VIEW} is missing (US-48, BR-23).
   *
   * @param query company ids, optional unit subtree filter, date range and list cap
   * @return accessibility flag, total matching count and capped items
   */
  ExpiringDocumentsSummary expiringSummary(ExpiringDocumentsSummary.Query query);
}
