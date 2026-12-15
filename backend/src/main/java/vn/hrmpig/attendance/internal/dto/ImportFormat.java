package vn.hrmpig.attendance.internal.dto;

/** How a timekeeper file is laid out (TASK-036). */
public enum ImportFormat {
  /** One punch per row, columns named by an import mapping (US-21). */
  COLUMNS,
  /** Wise Eye On 39 "BẢNG THỐNG KÊ CHẤM CÔNG": first/last punch per day and machine totals. */
  WISE_EYE_ON39
}
