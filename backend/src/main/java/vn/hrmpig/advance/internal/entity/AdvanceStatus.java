package vn.hrmpig.advance.internal.entity;

/** Lifecycle states of a purchasing advance (BR-45). */
public enum AdvanceStatus {
  PENDING_APPROVAL,
  PENDING_DISBURSEMENT,
  DISBURSED,
  PENDING_CONFIRMATION,
  SETTLED,
  REJECTED,
  CANCELLED;

  /** Whether money has been paid out and not yet confirmed settled. */
  public boolean unsettled() {
    return this == DISBURSED || this == PENDING_CONFIRMATION;
  }
}
