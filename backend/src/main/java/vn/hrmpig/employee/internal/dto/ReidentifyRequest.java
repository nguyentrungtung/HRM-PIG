package vn.hrmpig.employee.internal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Re-identification lookup request (US-52 AC2, UC-32): requires a {@code PSN} code and a reason of
 * at least 10 trimmed characters.
 */
public record ReidentifyRequest(
    @NotBlank @Size(max = 40) String pseudonym, @NotBlank @Size(max = 500) String reason) {}
