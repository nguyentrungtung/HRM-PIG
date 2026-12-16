package vn.hrmpig.onboarding;

/** Lifecycle status of an employee checklist (US-47, BR-37). */
public enum ChecklistStatus {
  /** Đang thực hiện. */
  OPEN,
  /** Đã đóng (mọi việc đã hoàn thành hoặc bỏ qua có lý do). */
  CLOSED,
  /** Đã huỷ (ví dụ huỷ ngày nghỉ việc trước khi có hiệu lực). */
  CANCELLED
}
