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

  /** For JPA only. */
  protected RequestStep() {}

  /** Creates a step of the frozen route. */
  public RequestStep(ApproverKind kind, StepState state, String note, boolean companyHr) {
    this.kind = kind;
    this.state = state;
    this.note = note;
    this.companyHr = companyHr;
  }

  /** The step waits for a decision now. */
  public void open() {
    this.state = StepState.PENDING;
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
}
