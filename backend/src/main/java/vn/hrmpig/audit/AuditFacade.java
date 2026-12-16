package vn.hrmpig.audit;

import java.util.List;
import org.springframework.data.domain.Pageable;
import vn.hrmpig.shared.PageResponse;

/** Writes and queries the append-only audit log (BR-20, US-51). */
public interface AuditFacade {

  /**
   * Adds {@code entry} in the caller's transaction, so it is kept exactly when the caller's work
   * is. The group comes from the current tenant and the client IP from the active HTTP request.
   *
   * @param entry what to log
   */
  void record(AuditEntry entry);

  /**
   * Searches audit entries visible to the current tenant matching {@code filter}.
   *
   * @param filter query criteria
   * @param pageable page and sort request
   * @return matching page of audit records
   */
  PageResponse<AuditLogRecord> search(AuditLogFilter filter, Pageable pageable);

  /**
   * Returns up to {@code limit} audit entries matching {@code filter}, ordered newest first.
   *
   * @param filter query criteria
   * @param limit maximum number of rows to fetch (must be positive)
   * @return matching audit records up to {@code limit}
   */
  List<AuditLogRecord> listForExport(AuditLogFilter filter, int limit);
}
