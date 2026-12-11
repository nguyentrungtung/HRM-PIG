package vn.hrmpig.workflow.internal.entity;

/** State of one step of a request's frozen route. */
public enum StepState {
  /** Not reached yet. */
  WAITING,
  /** Waits for a decision now. */
  PENDING,
  /** Approved. */
  APPROVED,
  /** Rejected; the request ended. */
  REJECTED,
  /** Its condition did not hold when the request was sent. */
  SKIPPED
}
