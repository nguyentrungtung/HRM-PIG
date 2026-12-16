package vn.hrmpig.attendance.internal.dto;

import jakarta.validation.constraints.Size;

/**
 * Closing the month (TASK-036 AC34).
 *
 * @param force close although requests of the month are still waiting
 * @param reason why, required with {@code force}
 */
public record TimesheetCloseRequest(Boolean force, @Size(max = 500) String reason) {}
