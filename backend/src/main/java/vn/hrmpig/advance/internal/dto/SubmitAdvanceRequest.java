package vn.hrmpig.advance.internal.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import vn.hrmpig.advance.internal.entity.AdvanceCategory;

/** Submit a new purchasing advance request (US-54). */
public record SubmitAdvanceRequest(
    @NotNull @Min(1) Long requestedAmount,
    @NotNull AdvanceCategory category,
    @NotBlank @Size(max = 500) String purpose,
    LocalDate neededDate,
    @Size(max = 1000) String note) {}
