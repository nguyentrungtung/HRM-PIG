package vn.hrmpig.identity.internal.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Replaces the account's roles in the companies the caller sees.
 *
 * @param assignments the new roles (may be empty)
 */
public record AssignmentsRequest(
    @NotNull @Size(max = 20) List<@NotNull @Valid AssignmentDto> assignments) {}
