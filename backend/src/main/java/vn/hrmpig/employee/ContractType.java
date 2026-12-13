package vn.hrmpig.employee;

/** Kinds of labour contract (BR-06). */
public enum ContractType {
  /** Probation: has an end date. */
  PROBATION,
  /** Fixed term: has an end date. */
  FIXED_TERM,
  /** Indefinite: no end date. */
  INDEFINITE;

  /** Whether contracts of this kind must have an end date after the start. */
  public boolean hasTerm() {
    return this != INDEFINITE;
  }
}
