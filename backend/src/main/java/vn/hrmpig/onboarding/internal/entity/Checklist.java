package vn.hrmpig.onboarding.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import vn.hrmpig.onboarding.ChecklistKind;
import vn.hrmpig.onboarding.ChecklistStatus;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/** Employee onboarding or offboarding checklist instance (US-46, US-47, BR-37). */
@Entity
@Table(name = "onb_checklist")
public class Checklist extends CompanyScopedEntity {

  @Column(name = "employee_id", nullable = false, updatable = false)
  private UUID employeeId;

  @Column(name = "template_id", updatable = false)
  private UUID templateId;

  @Enumerated(EnumType.STRING)
  @Column(name = "kind", nullable = false, length = 12, updatable = false)
  private ChecklistKind kind;

  @Column(name = "reference_date", nullable = false)
  private LocalDate referenceDate;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 12)
  private ChecklistStatus status = ChecklistStatus.OPEN;

  @Column(name = "closed_at")
  private Instant closedAt;

  @Column(name = "closed_by_account_id")
  private UUID closedByAccountId;

  @Column(name = "closed_by_email", length = 255)
  private String closedByEmail;

  /** For JPA only. */
  protected Checklist() {}

  /** Creates an open checklist for {@code employeeId}. */
  public Checklist(
      UUID groupId,
      UUID companyId,
      UUID employeeId,
      UUID templateId,
      ChecklistKind kind,
      LocalDate referenceDate) {
    super(groupId, companyId);
    this.employeeId = employeeId;
    this.templateId = templateId;
    this.kind = kind;
    this.referenceDate = referenceDate;
    this.status = ChecklistStatus.OPEN;
  }

  /** Updates the reference date (hire date or moved leaving date) while the checklist is open. */
  public void updateReferenceDate(LocalDate referenceDate) {
    this.referenceDate = referenceDate;
  }

  /** Marks the checklist closed when all items are done or skipped with a reason (BR-37). */
  public void close(UUID actorAccountId, String actorEmail, Instant at) {
    this.status = ChecklistStatus.CLOSED;
    this.closedAt = at;
    this.closedByAccountId = actorAccountId;
    this.closedByEmail = actorEmail;
  }

  /** Marks an open checklist cancelled (for example when a recorded leaving is withdrawn). */
  public void cancel() {
    this.status = ChecklistStatus.CANCELLED;
  }

  public UUID getEmployeeId() {
    return employeeId;
  }

  public UUID getTemplateId() {
    return templateId;
  }

  public ChecklistKind getKind() {
    return kind;
  }

  public LocalDate getReferenceDate() {
    return referenceDate;
  }

  public ChecklistStatus getStatus() {
    return status;
  }

  public Instant getClosedAt() {
    return closedAt;
  }

  public UUID getClosedByAccountId() {
    return closedByAccountId;
  }

  public String getClosedByEmail() {
    return closedByEmail;
  }
}
