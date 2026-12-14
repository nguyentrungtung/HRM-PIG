package vn.hrmpig.advance.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/** Purchasing advance request, disbursement, and settlement state (US-54, US-55, BR-45). */
@Entity
@Table(name = "adv_advance")
public class Advance extends CompanyScopedEntity {

  @Column(name = "code", nullable = false, length = 30, updatable = false)
  private String code;

  @Column(name = "workflow_request_id", nullable = false, updatable = false)
  private UUID workflowRequestId;

  @Column(name = "submitter_employee_id", nullable = false, updatable = false)
  private UUID submitterEmployeeId;

  @Column(name = "submitter_account_id", nullable = false, updatable = false)
  private UUID submitterAccountId;

  @Column(name = "submitter_unit_id", nullable = false, updatable = false)
  private UUID submitterUnitId;

  @Column(name = "submitter_name", nullable = false, length = 200, updatable = false)
  private String submitterName;

  @Enumerated(EnumType.STRING)
  @Column(name = "category", nullable = false, length = 20, updatable = false)
  private AdvanceCategory category;

  @Column(name = "purpose", nullable = false, length = 500, updatable = false)
  private String purpose;

  @Column(name = "requested_amount", nullable = false, updatable = false)
  private long requestedAmount;

  @Column(name = "needed_date", updatable = false)
  private LocalDate neededDate;

  @Column(name = "note", length = 1000, updatable = false)
  private String note;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 25)
  private AdvanceStatus status;

  @Column(name = "rejection_reason", length = 500)
  private String rejectionReason;

  @Column(name = "disbursed_amount")
  private Long disbursedAmount;

  @Column(name = "disbursed_date")
  private LocalDate disbursedDate;

  @Enumerated(EnumType.STRING)
  @Column(name = "disbursement_method", length = 20)
  private PaymentMethod disbursementMethod;

  @Column(name = "disbursed_by_account_id")
  private UUID disbursedByAccountId;

  @Column(name = "disbursed_by_name", length = 200)
  private String disbursedByName;

  @Column(name = "disbursement_note", length = 500)
  private String disbursementNote;

  @Column(name = "settlement_due_date")
  private LocalDate settlementDueDate;

  @Column(name = "total_spent")
  private Long totalSpent;

  @Column(name = "difference_amount")
  private Long differenceAmount;

  @Column(name = "settlement_submitted_at")
  private Instant settlementSubmittedAt;

  @Column(name = "return_reason", length = 500)
  private String returnReason;

  @Column(name = "settled_at")
  private Instant settledAt;

  @Column(name = "settled_by_account_id")
  private UUID settledByAccountId;

  @Column(name = "settled_by_name", length = 200)
  private String settledByName;

  @Enumerated(EnumType.STRING)
  @Column(name = "settlement_method", length = 20)
  private PaymentMethod settlementMethod;

  @Column(name = "settlement_note", length = 500)
  private String settlementNote;

  /** JPA constructor. */
  protected Advance() {}

  /** Creates a new advance linked to a workflow request. */
  @SuppressWarnings("PMD.ExcessiveParameterList")
  public Advance(
      UUID groupId,
      UUID companyId,
      String code,
      UUID workflowRequestId,
      Submitter submitter,
      RequestDetails details,
      AdvanceStatus initialStatus) {
    super(groupId, companyId);
    this.code = code;
    this.workflowRequestId = workflowRequestId;
    this.submitterEmployeeId = submitter.employeeId();
    this.submitterAccountId = submitter.accountId();
    this.submitterUnitId = submitter.unitId();
    this.submitterName = submitter.name();
    this.category = details.category();
    this.purpose = details.purpose();
    this.requestedAmount = details.requestedAmount();
    this.neededDate = details.neededDate();
    this.note = details.note();
    this.status = initialStatus;
  }

  /** Who submitted the advance. */
  public record Submitter(UUID employeeId, UUID accountId, UUID unitId, String name) {}

  /** Details of the advance request. */
  public record RequestDetails(
      AdvanceCategory category,
      String purpose,
      long requestedAmount,
      LocalDate neededDate,
      String note) {}

  /** Disbursement facts recorded by HR. */
  public record Disbursement(
      long amount,
      LocalDate date,
      PaymentMethod method,
      UUID actorAccountId,
      String actorName,
      String note,
      LocalDate dueDate) {}

  /** Moves to PENDING_DISBURSEMENT after workflow approval. */
  public void markApproved() {
    this.status = AdvanceStatus.PENDING_DISBURSEMENT;
  }

  /** Moves to REJECTED with optional reason. */
  public void markRejected(String reason) {
    this.status = AdvanceStatus.REJECTED;
    this.rejectionReason = reason;
  }

  /** Moves to CANCELLED before disbursement. */
  public void markCancelled() {
    this.status = AdvanceStatus.CANCELLED;
  }

  /** Records disbursement details and sets settlement due date. */
  public void disburse(Disbursement d) {
    this.status = AdvanceStatus.DISBURSED;
    this.disbursedAmount = d.amount();
    this.disbursedDate = d.date();
    this.disbursementMethod = d.method();
    this.disbursedByAccountId = d.actorAccountId();
    this.disbursedByName = d.actorName();
    this.disbursementNote = d.note();
    this.settlementDueDate = d.dueDate();
  }

  /** Moves to PENDING_CONFIRMATION with computed totals. */
  public void submitSettlement(long totalSpent, long difference, Instant submittedAt) {
    this.status = AdvanceStatus.PENDING_CONFIRMATION;
    this.totalSpent = totalSpent;
    this.differenceAmount = difference;
    this.settlementSubmittedAt = submittedAt;
    this.returnReason = null;
  }

  /** Returns settlement to DISBURSED with reason. */
  public void returnSettlement(String reason) {
    this.status = AdvanceStatus.DISBURSED;
    this.returnReason = reason;
  }

  /** Locks the advance as SETTLED. */
  public void confirmSettlement(
      UUID actorAccountId, String actorName, PaymentMethod method, String note, Instant settledAt) {
    this.status = AdvanceStatus.SETTLED;
    this.settledByAccountId = actorAccountId;
    this.settledByName = actorName;
    this.settlementMethod = method;
    this.settlementNote = note;
    this.settledAt = settledAt;
  }

  public String getCode() {
    return code;
  }

  public UUID getWorkflowRequestId() {
    return workflowRequestId;
  }

  public UUID getSubmitterEmployeeId() {
    return submitterEmployeeId;
  }

  public UUID getSubmitterAccountId() {
    return submitterAccountId;
  }

  public UUID getSubmitterUnitId() {
    return submitterUnitId;
  }

  public String getSubmitterName() {
    return submitterName;
  }

  public AdvanceCategory getCategory() {
    return category;
  }

  public String getPurpose() {
    return purpose;
  }

  public long getRequestedAmount() {
    return requestedAmount;
  }

  public LocalDate getNeededDate() {
    return neededDate;
  }

  public String getNote() {
    return note;
  }

  public AdvanceStatus getStatus() {
    return status;
  }

  public String getRejectionReason() {
    return rejectionReason;
  }

  public Long getDisbursedAmount() {
    return disbursedAmount;
  }

  public LocalDate getDisbursedDate() {
    return disbursedDate;
  }

  public PaymentMethod getDisbursementMethod() {
    return disbursementMethod;
  }

  public UUID getDisbursedByAccountId() {
    return disbursedByAccountId;
  }

  public String getDisbursedByName() {
    return disbursedByName;
  }

  public String getDisbursementNote() {
    return disbursementNote;
  }

  public LocalDate getSettlementDueDate() {
    return settlementDueDate;
  }

  public Long getTotalSpent() {
    return totalSpent;
  }

  public Long getDifferenceAmount() {
    return differenceAmount;
  }

  public Instant getSettlementSubmittedAt() {
    return settlementSubmittedAt;
  }

  public String getReturnReason() {
    return returnReason;
  }

  public Instant getSettledAt() {
    return settledAt;
  }

  public UUID getSettledByAccountId() {
    return settledByAccountId;
  }

  public String getSettledByName() {
    return settledByName;
  }

  public PaymentMethod getSettlementMethod() {
    return settlementMethod;
  }

  public String getSettlementNote() {
    return settlementNote;
  }
}
