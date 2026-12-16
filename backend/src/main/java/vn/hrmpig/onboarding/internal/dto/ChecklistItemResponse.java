package vn.hrmpig.onboarding.internal.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import vn.hrmpig.onboarding.internal.entity.AssigneeKind;
import vn.hrmpig.onboarding.internal.entity.ChecklistItemStatus;
import vn.hrmpig.onboarding.internal.entity.ItemSourceKind;

/** One item inside a checklist detail view (US-46, US-47). */
public record ChecklistItemResponse(
    UUID id,
    int position,
    ItemSourceKind sourceKind,
    String title,
    String description,
    AssigneeKind assigneeKind,
    UUID assigneeRoleId,
    UUID assigneeEmployeeId,
    String assigneeName,
    UUID assetId,
    String assetCode,
    LocalDate dueDate,
    ChecklistItemStatus status,
    Instant completedAt,
    String completedByEmail,
    String note,
    String skipReason,
    boolean canComplete,
    boolean canSkip) {}
