package vn.hrmpig.onboarding.internal.dto;

import java.time.LocalDate;
import java.util.UUID;
import vn.hrmpig.onboarding.ChecklistKind;
import vn.hrmpig.onboarding.ChecklistStatus;

/** Summary row in the company checklists list. */
public record ChecklistSummaryResponse(
    UUID id,
    UUID companyId,
    UUID employeeId,
    String employeeCode,
    String employeeName,
    ChecklistKind kind,
    LocalDate referenceDate,
    ChecklistStatus status,
    int totalItems,
    int resolvedItems) {}
