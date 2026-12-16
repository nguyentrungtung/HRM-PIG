package vn.hrmpig.workflow.internal.entity;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/**
 * A request sent by an employee (US-13) with the values and the approval route as they were when it
 * was sent: later changes to the request type do not touch it.
 */
@Entity
@Table(name = "wf_request")
public class Request extends CompanyScopedEntity {

  @Column(name = "request_type_id", nullable = false, updatable = false)
  private UUID requestTypeId;

  @Column(name = "type_name", nullable = false, updatable = false)
  private String typeName;

  @Enumerated(EnumType.STRING)
  @Column(name = "template_code", updatable = false)
  private RequestTypeTemplate templateCode;

  @Column(name = "submitter_employee_id", nullable = false, updatable = false)
  private UUID submitterEmployeeId;

  @Column(name = "submitter_account_id", nullable = false, updatable = false)
  private UUID submitterAccountId;

  @Column(name = "submitter_unit_id", nullable = false, updatable = false)
  private UUID submitterUnitId;

  @Column(name = "submitter_name", nullable = false, updatable = false)
  private String submitterName;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false)
  private RequestStatus status;

  @Column(name = "current_step")
  private Integer currentStep;

  @Column(name = "from_date", updatable = false)
  private LocalDate fromDate;

  @Column(name = "to_date", updatable = false)
  private LocalDate toDate;

  @Column(name = "days", updatable = false)
  private BigDecimal days;

  @Column(name = "submitted_at", nullable = false, updatable = false)
  private Instant submittedAt;

  @Column(name = "decided_at")
  private Instant decidedAt;

  /** Place among the submitter's requests of the type that month (TASK-036 AC16). */
  @Column(name = "quota_seq", updatable = false)
  private Integer quotaSeq;

  /** The type's monthly quota when the request was sent. */
  @Column(name = "quota_limit", updatable = false)
  private Integer quotaLimit;

  @Column(name = "revoke_reason")
  private String revokeReason;

  @Column(name = "revoked_by_name")
  private String revokedByName;

  /** Annual-leave days the approval took from carry-over; null when unknown. */
  @Column(name = "leave_from_carry_over")
  private BigDecimal leaveFromCarryOver;

  @ElementCollection
  @CollectionTable(name = "wf_request_value", joinColumns = @JoinColumn(name = "request_id"))
  @OrderColumn(name = "position")
  private List<RequestValue> values = new ArrayList<>();

  @ElementCollection
  @CollectionTable(name = "wf_request_step", joinColumns = @JoinColumn(name = "request_id"))
  @OrderColumn(name = "position")
  private List<RequestStep> steps = new ArrayList<>();

  @ElementCollection
  @CollectionTable(name = "wf_request_approver", joinColumns = @JoinColumn(name = "request_id"))
  private List<RequestApprover> approvers = new ArrayList<>();

  /** For JPA only. */
  protected Request() {}

  /**
   * Creates a request that is about to be sent.
   *
   * @param groupId group
   * @param companyId company
   * @param type the type it is sent as
   * @param submitter who sends it
   * @param submittedAt now
   */
  public Request(
      UUID groupId, UUID companyId, RequestType type, Submitter submitter, Instant submittedAt) {
    super(groupId, companyId);
    this.requestTypeId = type.getId();
    this.typeName = type.getName();
    this.templateCode = type.getTemplateCode();
    this.submitterEmployeeId = submitter.employeeId();
    this.submitterAccountId = submitter.accountId();
    this.submitterUnitId = submitter.unitId();
    this.submitterName = submitter.name();
    this.submittedAt = submittedAt;
    this.status = RequestStatus.PENDING;
  }

  /** Who sends a request. */
  public record Submitter(UUID employeeId, UUID accountId, UUID unitId, String name) {}

  /** Freezes the values and the days read from the system fields. */
  public void fill(
      List<RequestValue> given, LocalDate from, LocalDate to, BigDecimal numberOfDays) {
    this.values.addAll(given);
    this.fromDate = from;
    this.toDate = to;
    this.days = numberOfDays;
  }

  /** Records the place of the request against the type's monthly quota (AC16). */
  public void countAgainstQuota(int seq, int limit) {
    this.quotaSeq = seq;
    this.quotaLimit = limit;
  }

  /** HR takes the approved request back (AC36). */
  public void revoke(String reason, String byName, Instant at) {
    this.revokeReason = reason;
    this.revokedByName = byName;
    moveTo(RequestStatus.REVOKED, at);
  }

  public Integer getQuotaSeq() {
    return quotaSeq;
  }

  public Integer getQuotaLimit() {
    return quotaLimit;
  }

  public String getRevokeReason() {
    return revokeReason;
  }

  public String getRevokedByName() {
    return revokedByName;
  }

  public BigDecimal getLeaveFromCarryOver() {
    return leaveFromCarryOver;
  }

  /** Remembers the carry-over part of the leave taken on approval, for an exact refund. */
  public void tookLeave(BigDecimal fromCarryOver) {
    this.leaveFromCarryOver = fromCarryOver;
  }

  /** Freezes the route. */
  public void route(List<RequestStep> frozen, List<RequestApprover> named) {
    this.steps.addAll(frozen);
    this.approvers.addAll(named);
  }

  /** Replaces the assigned approvers of a newly opened step (e.g. when applying delegation). */
  public void replaceStepApprovers(int position, List<RequestApprover> updated) {
    this.approvers.removeIf(a -> a.getPosition() == position);
    this.approvers.addAll(updated);
  }

  /** Marks the step at {@code position} (from 1) as the one that waits, or closes the request. */
  public void waitAt(Integer position) {
    this.currentStep = position;
  }

  /** Moves the request to another status. */
  public void moveTo(RequestStatus next, Instant at) {
    this.status = next;
    if (!next.open()) {
      this.currentStep = null;
      this.decidedAt = at;
    }
  }

  public UUID getRequestTypeId() {
    return requestTypeId;
  }

  public String getTypeName() {
    return typeName;
  }

  public RequestTypeTemplate getTemplateCode() {
    return templateCode;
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

  public RequestStatus getStatus() {
    return status;
  }

  public Integer getCurrentStep() {
    return currentStep;
  }

  public LocalDate getFromDate() {
    return fromDate;
  }

  public LocalDate getToDate() {
    return toDate;
  }

  public BigDecimal getDays() {
    return days;
  }

  public Instant getSubmittedAt() {
    return submittedAt;
  }

  public Instant getDecidedAt() {
    return decidedAt;
  }

  public List<RequestValue> getValues() {
    return List.copyOf(values);
  }

  /** The steps in order; the list is live so a decision can change a step in place. */
  public List<RequestStep> getSteps() {
    return steps;
  }

  public List<RequestApprover> getApprovers() {
    return List.copyOf(approvers);
  }
}
