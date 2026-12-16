package vn.hrmpig.reporting.internal.dto;

import java.time.LocalDate;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import vn.hrmpig.audit.AuditAction;

/** Query filters for {@code GET /api/v1/audit-logs} and {@code /export} (US-51). */
public record AuditLogQuery(
    UUID companyId,
    UUID actorId,
    Boolean systemOnly,
    String entityType,
    UUID entityId,
    UUID employeeId,
    AuditAction action,
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {

  /** Whether only automated system entries ({@code actorId IS NULL}) are requested. */
  public boolean isSystemOnly() {
    return Boolean.TRUE.equals(systemOnly);
  }
}
