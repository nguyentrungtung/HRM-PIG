package vn.hrmpig.notification.internal.entity;

/** Types of in-app / e-mail notifications (US-15, US-16, US-17, BR-19). */
public enum NotificationKind {
  REQUEST_ASSIGNED,
  REQUEST_REMINDER,
  REQUEST_APPROVED,
  REQUEST_REJECTED,
  ANNOUNCEMENT,
  EVENT_REMINDER,
  CORRESPONDENCE_ASSIGNED,
  CORRESPONDENCE_REMINDER,
  PAYSLIP_PUBLISHED
}
