package vn.hrmpig.onboarding.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/** One item inside an employee's onboarding or offboarding checklist (US-46, US-47, BR-37). */
@Entity
@Table(name = "onb_item")
public class ChecklistItem extends CompanyScopedEntity {

  @Column(name = "checklist_id", nullable = false, updatable = false)
  private UUID checklistId;

  @Column(name = "position", nullable = false)
  private int position;

  @Enumerated(EnumType.STRING)
  @Column(name = "source_kind", nullable = false, length = 16, updatable = false)
  private ItemSourceKind sourceKind;

  @Column(name = "title", nullable = false, length = 200)
  private String title;

  @Column(name = "description", length = 500)
  private String description;

  @Enumerated(EnumType.STRING)
  @Column(name = "assignee_kind", nullable = false, length = 10)
  private AssigneeKind assigneeKind;

  @Column(name = "assignee_role_id")
  private UUID assigneeRoleId;

  @Column(name = "assignee_employee_id")
  private UUID assigneeEmployeeId;

  @Column(name = "asset_id", updatable = false)
  private UUID assetId;

  @Column(name = "asset_code", length = 40, updatable = false)
  private String assetCode;

  @Column(name = "due_date", nullable = false)
  private LocalDate dueDate;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 10)
  private ChecklistItemStatus status = ChecklistItemStatus.PENDING;

  @Column(name = "completed_at")
  private Instant completedAt;

  @Column(name = "completed_by_account_id")
  private UUID completedByAccountId;

  @Column(name = "completed_by_email", length = 255)
  private String completedByEmail;

  @Column(name = "note", length = 500)
  private String note;

  @Column(name = "skip_reason", length = 500)
  private String skipReason;

  /** For JPA only. */
  protected ChecklistItem() {}

  @SuppressWarnings("PMD.ExcessiveParameterList")
  private ChecklistItem(
      UUID groupId,
      UUID companyId,
      UUID checklistId,
      int position,
      ItemSourceKind sourceKind,
      String title,
      String description,
      AssigneeKind assigneeKind,
      UUID assigneeRoleId,
      UUID assigneeEmployeeId,
      UUID assetId,
      String assetCode,
      LocalDate dueDate) {
    super(groupId, companyId);
    this.checklistId = checklistId;
    this.position = position;
    this.sourceKind = sourceKind;
    this.title = title;
    this.description = description;
    this.assigneeKind = assigneeKind;
    this.assigneeRoleId = assigneeRoleId;
    this.assigneeEmployeeId = assigneeEmployeeId;
    this.assetId = assetId;
    this.assetCode = assetCode;
    this.dueDate = dueDate;
    this.status = ChecklistItemStatus.PENDING;
  }

  /** Creates a checklist item assigned to a company role. */
  @SuppressWarnings("PMD.ExcessiveParameterList")
  public static ChecklistItem forRole(
      UUID groupId,
      UUID companyId,
      UUID checklistId,
      int position,
      ItemSourceKind sourceKind,
      String title,
      String description,
      UUID roleId,
      UUID assetId,
      String assetCode,
      LocalDate dueDate) {
    return new ChecklistItem(
        groupId,
        companyId,
        checklistId,
        position,
        sourceKind,
        title,
        description,
        AssigneeKind.ROLE,
        roleId,
        null,
        assetId,
        assetCode,
        dueDate);
  }

  /** Creates a checklist item assigned to a specific employee. */
  @SuppressWarnings("PMD.ExcessiveParameterList")
  public static ChecklistItem forEmployee(
      UUID groupId,
      UUID companyId,
      UUID checklistId,
      int position,
      ItemSourceKind sourceKind,
      String title,
      String description,
      UUID employeeId,
      UUID assetId,
      String assetCode,
      LocalDate dueDate) {
    return new ChecklistItem(
        groupId,
        companyId,
        checklistId,
        position,
        sourceKind,
        title,
        description,
        AssigneeKind.EMPLOYEE,
        null,
        employeeId,
        assetId,
        assetCode,
        dueDate);
  }

  /** Updates due date when the checklist's reference date moves while the item is still pending. */
  public void reschedule(LocalDate dueDate) {
    this.dueDate = dueDate;
  }

  /** Marks the item completed. */
  public void markDone(UUID actorAccountId, String actorEmail, Instant at, String note) {
    this.status = ChecklistItemStatus.DONE;
    this.completedAt = at;
    this.completedByAccountId = actorAccountId;
    this.completedByEmail = actorEmail;
    this.note = note;
    this.skipReason = null;
  }

  /** Marks the item skipped with a mandatory reason (BR-37). */
  public void markSkipped(UUID actorAccountId, String actorEmail, Instant at, String reason) {
    this.status = ChecklistItemStatus.SKIPPED;
    this.completedAt = at;
    this.completedByAccountId = actorAccountId;
    this.completedByEmail = actorEmail;
    this.skipReason = reason;
    this.note = null;
  }

  public UUID getChecklistId() {
    return checklistId;
  }

  public int getPosition() {
    return position;
  }

  public ItemSourceKind getSourceKind() {
    return sourceKind;
  }

  public String getTitle() {
    return title;
  }

  public String getDescription() {
    return description;
  }

  public AssigneeKind getAssigneeKind() {
    return assigneeKind;
  }

  public UUID getAssigneeRoleId() {
    return assigneeRoleId;
  }

  public UUID getAssigneeEmployeeId() {
    return assigneeEmployeeId;
  }

  public UUID getAssetId() {
    return assetId;
  }

  public String getAssetCode() {
    return assetCode;
  }

  public LocalDate getDueDate() {
    return dueDate;
  }

  public ChecklistItemStatus getStatus() {
    return status;
  }

  public Instant getCompletedAt() {
    return completedAt;
  }

  public UUID getCompletedByAccountId() {
    return completedByAccountId;
  }

  public String getCompletedByEmail() {
    return completedByEmail;
  }

  public String getNote() {
    return note;
  }

  public String getSkipReason() {
    return skipReason;
  }
}
