package vn.hrmpig.onboarding.internal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;
import vn.hrmpig.onboarding.internal.entity.AssigneeKind;

/** HR request to add a manual item to an open checklist. */
public record AddChecklistItemRequest(
    @NotBlank @Size(max = 200) String title,
    @Size(max = 500) String description,
    AssigneeKind assigneeKind,
    UUID assigneeRoleId,
    UUID assigneeEmployeeId,
    @NotNull LocalDate dueDate) {}
