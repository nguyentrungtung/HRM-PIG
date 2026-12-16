package vn.hrmpig.onboarding.internal.entity;

import java.util.UUID;

/**
 * One task definition stored inside {@code onb_template.items} (US-46, BR-37).
 *
 * @param id stable item id inside template
 * @param title task title
 * @param description optional task description
 * @param assigneeKind ROLE or EMPLOYEE
 * @param assigneeRoleId target role id when {@code assigneeKind == ROLE}
 * @param assigneeEmployeeId target employee id when {@code assigneeKind == EMPLOYEE}
 * @param dueOffsetDays offset in days relative to hire date or leaving date
 */
public record TemplateItemSpec(
    UUID id,
    String title,
    String description,
    AssigneeKind assigneeKind,
    UUID assigneeRoleId,
    UUID assigneeEmployeeId,
    int dueOffsetDays) {}
