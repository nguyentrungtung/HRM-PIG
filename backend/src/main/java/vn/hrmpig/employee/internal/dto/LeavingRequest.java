package vn.hrmpig.employee.internal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * Records that an employee leaves (BR-41, TASK-023).
 *
 * @param lastDay last working day, not before the hire date
 * @param reason why the employee leaves
 */
public record LeavingRequest(
    @NotNull LocalDate lastDay, @NotBlank @Size(max = 500) String reason) {}
