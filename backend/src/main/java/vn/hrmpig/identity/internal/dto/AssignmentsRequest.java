package vn.hrmpig.identity.internal.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Deprecated in TASK-057 (sunset 2027-03-31): use {@code PUT/DELETE
 * /api/v1/accounts/{id}/companies/{companyId}/role}.
 *
 * @param assignments the new roles (may be empty; at most one per company)
 */
public record AssignmentsRequest(
    @NotNull @Size(max = 20) List<@NotNull @Valid AssignmentDto> assignments) {}
