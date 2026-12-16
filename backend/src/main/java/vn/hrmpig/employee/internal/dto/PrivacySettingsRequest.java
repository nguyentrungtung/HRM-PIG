package vn.hrmpig.employee.internal.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** Updates company pseudonymization retention years (1..100). */
public record PrivacySettingsRequest(
    @Min(1) @Max(100) int pseudonymizeAfterYears, @NotNull Long version) {}
