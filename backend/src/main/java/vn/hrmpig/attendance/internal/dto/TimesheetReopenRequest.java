package vn.hrmpig.attendance.internal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Opening a closed month again (TASK-036 AC3).
 *
 * @param reason why, required
 */
public record TimesheetReopenRequest(@NotBlank @Size(max = 500) String reason) {}
