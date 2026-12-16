package vn.hrmpig.workflow.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.time.Instant;
import java.util.UUID;

/** One step of the route a request was sent with (row of {@code wf_request_step}). */
@Embeddable
public class RequestStep {

  @Enumerated(EnumType.STRING)
  @Column(name = "kind", nullable = false)
  private ApproverKind kind;

  @Enumerated(EnumType.STRING)
  @Column(name = "state", nullable = false)
  private StepState state;

  @Column(name = "note", nullable = false)
  private String note;

  @Column(name = "company_hr", nullable = false)
  private boolean companyHr;

  @Column(name = "decided_by_account_id")
  private UUID decidedByAccountId;

  @Column(name = "decided_by_name")
  private String decidedByName;

  @Column(name = "decided_at")
  private Instant decidedAt;

  @Column(name = "reason")
  private String reason;

  @Column(name = "opened_at")
  private Instant openedAt;

  @Column(name = "reminded_at")
  private Instant remindedAt;

  /** For JPA only. */
  protected RequestStep() {}

  /** Creates a step of the frozen route. */
  public RequestStep(ApproverKind kind, StepState state, String note, boolean companyHr) {
    this(kind, state, note, companyHr, null);
  }

  /** Creates a step of the frozen route with an optional initial {@code openedAt}. */
  public RequestStep(
      ApproverKind kind, StepState state, String note, boolean companyHr, Instant openedAt) {
    this.kind = kind;
    this.state = state;
    this.note = note;
    this.companyHr = companyHr;
    this.openedAt = openedAt;
  }

  /** The step waits for a decision now. */
  public void open(Instant at) {
    this.state = StepState.PENDING;
    this.openedAt = at;
  }

  /** Records when an overdue reminder was emitted for this step. */
  public void markReminded(Instant at) {
    this.remindedAt = at;
  }

  /** Records the decision of {@code accountId}. */
  public void decide(
      StepState decision, UUID accountId, String name, Instant at, String reasonGiven) {
    this.state = decision;
    this.decidedByAccountId = accountId;
    this.decidedByName = name;
    this.decidedAt = at;
    this.reason = reasonGiven;
  }

  public ApproverKind getKind() {
    return kind;
  }

  public StepState getState() {
    return state;
  }

  public String getNote() {
    return note;
  }

  public boolean isCompanyHr() {
    return companyHr;
  }

  public UUID getDecidedByAccountId() {
    return decidedByAccountId;
  }

  public String getDecidedByName() {
    return decidedByName;
  }

  public Instant getDecidedAt() {
    return decidedAt;
  }

  public String getReason() {
    return reason;
  }

  public Instant getOpenedAt() {
    return openedAt;
  }

  public Instant getRemindedAt() {
    return remindedAt;
  }
}
