package vn.hrmpig.correspondence.internal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Request payload to update mutable correspondence register settings with optimistic locking. */
public record UpdateRegisterRequest(
    @NotBlank @Size(max = 100) String name,
    @Size(max = 30) String code,
    @NotNull Boolean active,
    @NotNull Boolean isDefault,
    @NotNull Long version) {}
