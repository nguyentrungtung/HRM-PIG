package vn.hrmpig.workflow.internal.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Map;
import java.util.UUID;

/**
 * Who would send the request, with what values (route preview, TASK-026).
 *
 * @param employeeId the would-be submitter
 * @param values field values by field id, numbers as text; absent = empty
 */
public record RoutePreviewRequest(
    @NotNull UUID employeeId, @Size(max = 30) Map<UUID, @Size(max = 5000) String> values) {}
