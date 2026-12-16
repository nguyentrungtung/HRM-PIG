package vn.hrmpig.audit.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;
import vn.hrmpig.audit.AuditAction;
import vn.hrmpig.audit.AuditEntry;
import vn.hrmpig.audit.AuditLogRecord;
import vn.hrmpig.shared.tenant.TenantFilters;

/** A row of {@code audit_log}; written once, never updated. */
@Entity
@Immutable
@Table(name = "audit_log")
@Filter(name = TenantFilters.GROUP)
@Filter(name = TenantFilters.COMPANY)
public class AuditLogEntry {

  @Id
  @GeneratedValue
  @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
  private UUID id;

  @Column(name = "group_id", nullable = false, updatable = false)
  private UUID groupId;

  @Column(name = "company_id", updatable = false)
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

  @Column(name = "ip_address", length = 45, updatable = false)
  private String ipAddress;

  /** For JPA only. */
  protected AuditLogEntry() {}

  /**
   * Creates the row of {@code entry}.
   *
   * @param groupId the group of the current tenant
   * @param entry what to log
   * @param occurredAt when
   * @param ipAddress caller IP address, or {@code null} outside HTTP requests
   */
  public AuditLogEntry(UUID groupId, AuditEntry entry, Instant occurredAt, String ipAddress) {
    this.groupId = groupId;
    this.companyId = entry.companyId();
    this.actorId = entry.actor().id();
    this.actorEmail = entry.actor().email();
    this.action = entry.action();
    this.entityType = entry.entityType();
    this.entityId = entry.entityId();
    this.fields = entry.fields().toArray(String[]::new);
    this.occurredAt = occurredAt;
    this.ipAddress = ipAddress;
  }

  public UUID getId() {
    return id;
  }

  public UUID getGroupId() {
    return groupId;
  }

  public UUID getCompanyId() {
    return companyId;
  }

  public UUID getActorId() {
    return actorId;
  }

  public String getActorEmail() {
    return actorEmail;
  }

  public AuditAction getAction() {
    return action;
  }

  public String getEntityType() {
    return entityType;
  }

  public UUID getEntityId() {
    return entityId;
  }

  public String[] getFields() {
    return fields == null ? new String[0] : fields.clone();
  }

  public Instant getOccurredAt() {
    return occurredAt;
  }

  public String getIpAddress() {
    return ipAddress;
  }

  /** Converts this entity to the public read DTO. */
  public AuditLogRecord toRecord() {
    return new AuditLogRecord(
        id,
        companyId,
        actorId,
        actorEmail,
        action,
        entityType,
        entityId,
        fields == null ? List.of() : List.of(fields),
        occurredAt,
        ipAddress);
  }
}
