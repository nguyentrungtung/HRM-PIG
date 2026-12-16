package vn.hrmpig.onboarding.internal.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import vn.hrmpig.onboarding.ChecklistKind;
import vn.hrmpig.onboarding.ChecklistStatus;

/** Full checklist with its ordered items and permissions (US-47). */
public record ChecklistDetailResponse(
    UUID id,
    UUID companyId,
    UUID employeeId,
    String employeeCode,
    String employeeName,
    UUID templateId,
    ChecklistKind kind,
    LocalDate referenceDate,
    ChecklistStatus status,
    int totalItems,
    int resolvedItems,
    boolean canManage,
    boolean canClose,
    Instant closedAt,
    String closedByEmail,
    List<ChecklistItemResponse> items) {}
