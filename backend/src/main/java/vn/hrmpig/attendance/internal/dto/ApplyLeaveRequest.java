package vn.hrmpig.attendance.internal.dto;

/**
 * Ticks or unticks "Áp dụng phép" on a day (TASK-036 AC18).
 *
 * @param apply ticked
 */
public record ApplyLeaveRequest(boolean apply) {}
