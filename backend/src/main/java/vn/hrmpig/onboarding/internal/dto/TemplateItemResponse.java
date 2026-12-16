package vn.hrmpig.onboarding.internal.dto;

import java.util.UUID;
import vn.hrmpig.onboarding.internal.entity.AssigneeKind;

/** One item returned inside a checklist template (US-46). */
public record TemplateItemResponse(
    UUID id,
    String title,
    String description,
    AssigneeKind assigneeKind,
    UUID assigneeRoleId,
    UUID assigneeEmployeeId,
    String assigneeName,
    int dueOffsetDays) {}
