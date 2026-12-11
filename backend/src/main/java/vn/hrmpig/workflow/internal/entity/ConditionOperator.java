package vn.hrmpig.workflow.internal.entity;

/** Comparison of a step condition: all six on numbers, {@link #EQ} and {@link #NE} on choices. */
public enum ConditionOperator {
  EQ,
  NE,
  GT,
  GE,
  LT,
  LE;

  /** Whether the operator compares order, so it only applies to numbers. */
  public boolean ordering() {
    return this != EQ && this != NE;
  }
}
