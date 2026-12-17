package vn.hrmpig.correspondence;

/** Lifecycle status of an incoming or outgoing letter (BR-34, BR-35). */
public enum LetterStatus {
  /** Incoming: newly registered and numbered. */
  NEW,
  /** Incoming: routed to at least one assignee with pending work. */
  IN_PROGRESS,
  /** Incoming: all assignments completed. */
  COMPLETED,
  /** Outgoing: editable draft without an assigned number. */
  DRAFT,
  /** Outgoing: submitted to workflow and awaiting approval. */
  PENDING_APPROVAL,
  /** Outgoing: workflow approved and sequential number assigned, awaiting scan upload. */
  NUMBERED,
  /** Outgoing: signed scan uploaded and published (locked). */
  PUBLISHED,
  /** Outgoing: draft cancelled. */
  CANCELLED
}
