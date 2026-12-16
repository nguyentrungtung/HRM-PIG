package vn.hrmpig.onboarding.internal.dto;

import java.time.LocalDate;
import java.util.UUID;
import vn.hrmpig.onboarding.ChecklistKind;
import vn.hrmpig.onboarding.internal.entity.ItemSourceKind;

/** Pending checklist item assigned to the caller (via employee id or role). */
public record AssignedItemResponse(
    UUID id,
    UUID checklistId,
    ChecklistKind checklistKind,
    UUID employeeId,
    String employeeCode,
    String employeeName,
    ItemSourceKind sourceKind,
    String title,
    UUID assetId,
    String assetCode,
    LocalDate dueDate,
    String assigneeName) {}
