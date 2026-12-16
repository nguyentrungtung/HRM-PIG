package vn.hrmpig.onboarding.internal.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import vn.hrmpig.onboarding.internal.entity.AssigneeKind;

/** One item inside a template create/update request (US-46). */
public record TemplateItemRequest(
    UUID id,
    @NotBlank @Size(max = 200) String title,
    @Size(max = 500) String description,
    AssigneeKind assigneeKind,
    UUID assigneeRoleId,
    UUID assigneeEmployeeId,
    @Min(-365) @Max(365) int dueOffsetDays) {}
