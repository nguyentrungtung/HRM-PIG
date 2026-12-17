package vn.hrmpig.correspondence.internal.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import vn.hrmpig.correspondence.LetterDirection;

/** Request payload to create an annual correspondence register. */
public record CreateRegisterRequest(
    @NotNull LetterDirection direction,
    @NotBlank @Size(max = 100) String name,
    @Size(max = 30) String code,
    @NotNull @Min(2000) @Max(2100) Integer year,
    Boolean isDefault) {}
