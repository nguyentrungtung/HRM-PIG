package vn.hrmpig.calendar.internal.entity;

/** Audience targeting mode of a calendar event. */
public enum CalendarAudienceType {
  /** Personal event visible only to its owner. */
  SELF,
  /** Company event visible to all active employees in the company. */
  COMPANY,
  /** Company event visible to selected units (subtrees) and/or employees. */
  TARGETED
}
