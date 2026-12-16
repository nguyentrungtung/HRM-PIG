package vn.hrmpig.workflow.internal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Payload to revoke an approved request (TASK-036 AC36: reason required, at most 500 chars).
 *
 * @param reason why HR takes the request back
 * @param version the version HR saw, or {@code null}
 */
public record RevokeRequestRequest(@NotBlank @Size(max = 500) String reason, Long version) {}
