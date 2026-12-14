package vn.hrmpig.advance.internal.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** Update company settlement deadline days (BR-45). */
public record AdvanceSettingsRequest(
    @NotNull @Min(1) @Max(365) Integer settlementDays, Long version) {}
