package vn.hrmpig.employee.internal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Moves an employee to another unit, title or direct manager in the same company (FR-05).
 *
 * @param effectiveDate first day of the new post: after the current post started; a day up to today
 *     applies at once, a later one when that day comes
 * @param unitId the new unit
 * @param jobTitle the new title
 * @param managerId the new direct manager, may be absent
 */
public record TransferRequest(
    @NotNull LocalDate effectiveDate,
    @NotNull UUID unitId,
    @NotBlank @Size(max = 100) String jobTitle,
    UUID managerId) {}
