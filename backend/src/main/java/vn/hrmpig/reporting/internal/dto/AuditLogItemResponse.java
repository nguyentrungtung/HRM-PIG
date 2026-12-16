package vn.hrmpig.reporting.internal.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import vn.hrmpig.audit.AuditAction;

/** One enriched audit log row returned to the UI (US-51). */
public record AuditLogItemResponse(
    UUID id,
    UUID companyId,
    String companyName,
    UUID actorId,
    String actorEmail,
    String actorDisplay,
    AuditAction action,
    String entityType,
    UUID entityId,
    String entityLabel,
    List<String> fields,
    List<String> fieldLabels,
    Instant occurredAt,
    String occurredAtDisplay,
    String ipAddress) {

  /** Copies field lists defensively. */
  public AuditLogItemResponse {
    fields = fields == null ? List.of() : List.copyOf(fields);
    fieldLabels = fieldLabels == null ? List.of() : List.copyOf(fieldLabels);
  }
}
