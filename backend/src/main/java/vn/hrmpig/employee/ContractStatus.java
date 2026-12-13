package vn.hrmpig.employee;

/** Status of a labour contract, derived from its dates on the day it is read (US-07). */
public enum ContractStatus {
  /** In force, more than 30 days from its end or without an end. */
  ACTIVE,
  /** Ends within 30 days (BR-06 notice window). */
  EXPIRING,
  /** Its end date has passed. */
  EXPIRED,
  /** Ended early on its termination date. */
  TERMINATED
}
