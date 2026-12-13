package vn.hrmpig.employee.internal.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * Ends a contract early (US-07).
 *
 * @param terminatedOn last working day under the contract, within the contract
 * @param reason why it ends
 * @param version version the editor saw
 */
public record TerminationRequest(
    @NotNull LocalDate terminatedOn,
    @NotBlank @Size(max = 500) String reason,
    @NotNull @Min(0) Long version) {}
