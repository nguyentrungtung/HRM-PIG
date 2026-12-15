package vn.hrmpig.workflow;

import java.util.Set;
import java.util.UUID;

/**
 * A request was approved or rejected for good, or one step was approved and the next is waiting
 * (US-14). Carries ids only (ADR-0005).
 *
 * @param requestId the request
 * @param companyId its company
 * @param submitterAccountId who sent it
 * @param outcome what happened
 * @param nextApproverAccountIds who may decide the next step; empty unless {@code outcome} is
 *     {@link Outcome#STEP_APPROVED}
 */
public record RequestDecided(
    UUID requestId,
    UUID companyId,
    UUID submitterAccountId,
    Outcome outcome,
    Set<UUID> nextApproverAccountIds) {

  /** What the decision did to the request. */
  public enum Outcome {
    /** One step was approved; the request goes on. */
    STEP_APPROVED,
    /** The last step was approved. */
    APPROVED,
    /** A step was rejected. */
    REJECTED,
    /** Cancelled by the submitter before final decision. */
    CANCELLED,
    /** HR revoked an approved request (TASK-036 AC36). */
    REVOKED
  }
}
