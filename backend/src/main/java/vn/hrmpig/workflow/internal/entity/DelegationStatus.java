package vn.hrmpig.workflow.internal.entity;

/** Lifecycle state of an approval delegation (US-15, BR-12). */
public enum DelegationStatus {
  /** Active within its configured date range. */
  ACTIVE,
  /** Revoked early by the delegator. */
  REVOKED
}
