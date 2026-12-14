package vn.hrmpig.employee.internal.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

/**
 * Sets the last day of a concurrent post.
 *
 * @param endDate last day, not before the first; absent to leave it open
 * @param version version the editor saw
 */
public record AssignmentEndRequest(LocalDate endDate, @NotNull @Min(0) Long version) {}
