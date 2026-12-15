package vn.hrmpig.attendance.internal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/**
 * Gives an employee the timekeeper code found in an import (TASK-036 AC28).
 *
 * @param attendanceCode the code
 * @param employeeId the employee
 */
public record AttendanceCodeLinkRequest(
    @NotBlank @Size(max = 50) String attendanceCode, @NotNull UUID employeeId) {}
