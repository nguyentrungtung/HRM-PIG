package vn.hrmpig.audit.internal.repository;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.repository.Repository;
import vn.hrmpig.audit.internal.entity.AuditLogEntry;

/** Insert-and-query-only access to {@code audit_log}: no update or delete methods on purpose. */
public interface AuditLogRepository
    extends Repository<AuditLogEntry, UUID>, JpaSpecificationExecutor<AuditLogEntry> {

  /**
   * Inserts {@code entry}.
   *
   * @param entry the new row
   * @return the saved row
   */
  AuditLogEntry save(AuditLogEntry entry);
}
