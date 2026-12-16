package vn.hrmpig.audit;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * One audit log line. {@code fields} holds field names only, never values (BR-20).
 *
 * @param companyId company the record belongs to, or {@code null} for whole-group operations
 * @param actor who did it
 * @param action what happened
 * @param entityType kind of record, e.g. {@code EMPLOYEE}
 * @param entityId the record
 * @param fields names of the fields shown or changed
 */
public record AuditEntry(
    UUID companyId,
    Actor actor,
    AuditAction action,
    String entityType,
    UUID entityId,
    List<String> fields) {

  /** Checks the required parts and copies the field list. */
  public AuditEntry {
    Objects.requireNonNull(actor, "actor");
    Objects.requireNonNull(action, "action");
    Objects.requireNonNull(entityType, "entityType");
    Objects.requireNonNull(entityId, "entityId");
    fields = fields == null ? List.of() : List.copyOf(fields);
  }

  /**
   * The account that acted; the e-mail is kept so the line stays readable after the account goes.
   *
   * @param id account id, or {@code null} for automated system jobs
   * @param email account e-mail at that moment
   */
  public record Actor(UUID id, String email) {}
}
