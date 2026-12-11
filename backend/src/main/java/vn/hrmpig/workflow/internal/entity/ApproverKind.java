package vn.hrmpig.workflow.internal.entity;

/** Who approves a step (BR-10). */
public enum ApproverKind {
  /** The submitter's direct manager; none set → the head of the submitter's unit (Q1). */
  DIRECT_MANAGER,
  /** Head of the submitter's unit. */
  UNIT_HEAD,
  /** Head of the parent of the submitter's unit. */
  PARENT_UNIT_HEAD,
  /** Accounts approving requests company-wide (Q3). */
  COMPANY_HR,
  /** One named employee. */
  EMPLOYEE
}
