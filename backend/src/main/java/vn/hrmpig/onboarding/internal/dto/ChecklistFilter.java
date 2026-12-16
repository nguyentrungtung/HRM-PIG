package vn.hrmpig.onboarding.internal.dto;

import java.util.UUID;
import vn.hrmpig.onboarding.ChecklistKind;
import vn.hrmpig.onboarding.ChecklistStatus;

/** Filter parameters for listing company checklists. */
public record ChecklistFilter(
    ChecklistKind kind, ChecklistStatus status, UUID employeeId, boolean mine, String q) {}
