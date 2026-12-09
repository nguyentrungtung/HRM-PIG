package vn.hrmpig.identity.internal.entity;

/** Lifecycle of an account; only {@link #ACTIVE} may log in. */
public enum AccountStatus {
  PENDING,
  ACTIVE,
  DISABLED
}
