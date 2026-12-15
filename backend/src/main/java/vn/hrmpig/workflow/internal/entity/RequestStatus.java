package vn.hrmpig.workflow.internal.entity;

/** Where a request stands (US-13): open ones can still be decided or cancelled. */
public enum RequestStatus {
  /** Sent; the first step waits for a decision. */
  PENDING,
  /** At least one step is approved and a later one waits. */
  IN_REVIEW,
  /** Every step decided in favour. */
  APPROVED,
  /** A step rejected it (BR-11). */
  REJECTED,
  /** The submitter withdrew it before it was decided. */
  CANCELLED,
  /** HR took an approved request back, with a reason (TASK-036 AC36). */
  REVOKED;

  /** Whether the request can still be decided or cancelled. */
  public boolean open() {
    return this == PENDING || this == IN_REVIEW;
  }
}
