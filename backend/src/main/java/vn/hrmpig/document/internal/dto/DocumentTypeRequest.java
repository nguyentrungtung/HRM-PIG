package vn.hrmpig.document.internal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Create or update payload for a company document type. */
public record DocumentTypeRequest(
    @NotBlank @Size(max = 64) String code,
    @NotBlank @Size(max = 200) String name,
    boolean sensitive,
    boolean requiresExpiry,
    Boolean active,
    Boolean mandatory) {}
