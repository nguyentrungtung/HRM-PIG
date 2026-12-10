package vn.hrmpig.audit.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;
import vn.hrmpig.audit.AuditAction;
import vn.hrmpig.audit.AuditEntry;

/** A row of {@code audit_log}; written once, never updated. */
@Entity
@Immutable
@Table(name = "audit_log")
public class AuditLogEntry {

  @Id
  @GeneratedValue
  @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
  private UUID id;

  @Column(name = "group_id", nullable = false, updatable = false)
  private UUID groupId;

  @Column(name = "company_id", nullable = false, updatable = false)
  private UUID companyId;

  @Column(name = "actor_id", updatable = false)
  private UUID actorId;

  @Column(name = "actor_email", updatable = false)
  private String actorEmail;

  @Enumerated(EnumType.STRING)
  @Column(name = "action", nullable = false, updatable = false)
  private AuditAction action;

  @Column(name = "entity_type", nullable = false, updatable = false)
  private String entityType;

  @Column(name = "entity_id", nullable = false, updatable = false)
  private UUID entityId;

  @JdbcTypeCode(SqlTypes.ARRAY)
  @Column(name = "fields", nullable = false, updatable = false)
  private String[] fields;

  @Column(name = "occurred_at", nullable = false, updatable = false)
  private Instant occurredAt;

  /** For JPA only. */
  protected AuditLogEntry() {}

  /**
   * Creates the row of {@code entry}.
   *
   * @param groupId the group of the current tenant
   * @param entry what to log
   * @param occurredAt when
   */
  public AuditLogEntry(UUID groupId, AuditEntry entry, Instant occurredAt) {
    this.groupId = groupId;
    this.companyId = entry.companyId();
    this.actorId = entry.actor().id();
    this.actorEmail = entry.actor().email();
    this.action = entry.action();
    this.entityType = entry.entityType();
    this.entityId = entry.entityId();
    this.fields = entry.fields().toArray(String[]::new);
    this.occurredAt = occurredAt;
  }

  public UUID getId() {
    return id;
  }
}
