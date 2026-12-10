package vn.hrmpig.identity.internal.entity;

/** The data a role reaches (BR-02), from narrowest to widest. */
public enum RoleScope {
  /** Only the person's own records. */
  SELF,
  /** The assigned unit and its sub-units. */
  UNIT,
  /** The whole company of the role. */
  COMPANY,
  /** Every company of the group (consolidated reports, BR-01). */
  GROUP
}
