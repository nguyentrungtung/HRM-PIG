package vn.hrmpig.identity.internal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Accept an invitation by setting a password (US-09 AC1).
 *
 * @param token the token of the activation link
 * @param password 10–128 characters
 */
public record ActivateRequest(
    @NotBlank @Size(max = 100) String token, @NotNull @Size(min = 10, max = 128) String password) {}
