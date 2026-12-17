package vn.hrmpig.correspondence.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/** One handling assignment on an incoming letter, with due date and reminder state (AC2, AC3). */
@Entity
@Table(name = "cor_assignment")
public class CorrespondenceAssignment extends CompanyScopedEntity {

  @Column(name = "letter_id", nullable = false, updatable = false)
  private UUID letterId;

  @Column(name = "position", nullable = false, updatable = false)
  private int position;

  @Column(name = "assigned_by_account_id", nullable = false, updatable = false)
  private UUID assignedByAccountId;

  @Column(name = "assigned_by_name", nullable = false, length = 200)
  private String assignedByName;

  @Column(name = "assignee_employee_id", nullable = false, updatable = false)
  private UUID assigneeEmployeeId;

  @Column(name = "assignee_account_id", nullable = false, updatable = false)
  private UUID assigneeAccountId;

  @Column(name = "assignee_unit_id", nullable = false)
  private UUID assigneeUnitId;

  @Column(name = "assignee_name", nullable = false, length = 200)
  private String assigneeName;

  @Column(name = "instruction", nullable = false, length = 1000)
  private String instruction;

  @Column(name = "due_date", nullable = false)
  private LocalDate dueDate;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 12)
  private AssignmentStatus status;

  @Column(name = "result_note", length = 1000)
  private String resultNote;

  @Column(name = "completed_at")
  private Instant completedAt;

  @Column(name = "completed_by_account_id")
  private UUID completedByAccountId;

  @Column(name = "reminded_at")
  private Instant remindedAt;

  /** For JPA only. */
  protected CorrespondenceAssignment() {}

  /** Creates a pending assignment turn for an incoming letter. */
  public CorrespondenceAssignment(
      UUID groupId, UUID companyId, AssignmentActors actors, AssignmentSpec spec) {
    super(groupId, companyId);
    this.letterId = spec.letterId();
    this.position = spec.position();
    this.assignedByAccountId = actors.assignedByAccountId();
    this.assignedByName = actors.assignedByName();
    this.assigneeEmployeeId = actors.assigneeEmployeeId();
    this.assigneeAccountId = actors.assigneeAccountId();
    this.assigneeUnitId = actors.assigneeUnitId();
    this.assigneeName = actors.assigneeName();
    this.instruction = spec.instruction();
    this.dueDate = spec.dueDate();
    this.status = AssignmentStatus.PENDING;
  }

  /** Marks this assignment completed with an optional result note. */
  public void complete(UUID actorAccountId, String resultNote, Instant at) {
    this.status = AssignmentStatus.COMPLETED;
    this.resultNote = resultNote;
    this.completedAt = at;
    this.completedByAccountId = actorAccountId;
  }

  /** Marks this overdue assignment as reminded so the scheduler reminds only once (AC3). */
  public void markReminded(Instant at) {
    this.remindedAt = at;
  }

  public UUID getLetterId() {
    return letterId;
  }

  public int getPosition() {
    return position;
  }

  public UUID getAssignedByAccountId() {
    return assignedByAccountId;
  }

  public String getAssignedByName() {
    return assignedByName;
  }

  public UUID getAssigneeEmployeeId() {
    return assigneeEmployeeId;
  }

  public UUID getAssigneeAccountId() {
    return assigneeAccountId;
  }

  public UUID getAssigneeUnitId() {
    return assigneeUnitId;
  }

  public String getAssigneeName() {
    return assigneeName;
  }

  public String getInstruction() {
    return instruction;
  }

  public LocalDate getDueDate() {
    return dueDate;
  }

  public AssignmentStatus getStatus() {
    return status;
  }

  public String getResultNote() {
    return resultNote;
  }

  public Instant getCompletedAt() {
    return completedAt;
  }

  public UUID getCompletedByAccountId() {
    return completedByAccountId;
  }

  public Instant getRemindedAt() {
    return remindedAt;
  }

  /** Assigner and assignee identity snapshot. */
  public record AssignmentActors(
      UUID assignedByAccountId,
      String assignedByName,
      UUID assigneeEmployeeId,
      UUID assigneeAccountId,
      UUID assigneeUnitId,
      String assigneeName) {}

  /** Target letter turn and due-date payload. */
  public record AssignmentSpec(
      UUID letterId, int position, String instruction, LocalDate dueDate) {}
}
