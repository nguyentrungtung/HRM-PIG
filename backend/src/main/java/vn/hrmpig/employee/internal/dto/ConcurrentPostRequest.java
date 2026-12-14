package vn.hrmpig.employee.internal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;

/**
 * A second post held at the same time, in the same company (TASK-018 Q3: recorded only).
 *
 * @param unitId the unit
 * @param jobTitle the title
 * @param startDate first day, not before the hire date
 * @param endDate last day, absent when open
 */
public record ConcurrentPostRequest(
    @NotNull UUID unitId,
    @NotBlank @Size(max = 100) String jobTitle,
    @NotNull LocalDate startDate,
    LocalDate endDate) {}
