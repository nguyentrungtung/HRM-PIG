package vn.hrmpig.audit;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Read projection of an {@code audit_log} row returned by {@link AuditFacade}.
 *
 * @param id log entry id
 * @param companyId company id, or {@code null} for whole-group operations
 * @param actorId actor account id, or {@code null} for automated system jobs
 * @param actorEmail actor e-mail captured at the time of the action
 * @param action action performed
 * @param entityType target entity type
 * @param entityId target entity id
 * @param fields field or filter names (never sensitive values)
 * @param occurredAt UTC timestamp of the action
 * @param ipAddress caller IP address, or {@code null} for background jobs
 */
public record AuditLogRecord(
    UUID id,
    UUID companyId,
    UUID actorId,
    String actorEmail,
    AuditAction action,
    String entityType,
    UUID entityId,
    List<String> fields,
    Instant occurredAt,
    String ipAddress) {

  /** Copies the field list defensively. */
  public AuditLogRecord {
    fields = fields == null ? List.of() : List.copyOf(fields);
  }
}
