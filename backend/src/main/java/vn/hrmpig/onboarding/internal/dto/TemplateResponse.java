package vn.hrmpig.onboarding.internal.dto;

import java.util.List;
import java.util.UUID;
import vn.hrmpig.onboarding.ChecklistKind;

/** Checklist template details (US-46). */
public record TemplateResponse(
    UUID id,
    UUID companyId,
    ChecklistKind kind,
    String name,
    String description,
    boolean active,
    boolean isDefault,
    UUID assetReturnRoleId,
    String assetReturnRoleName,
    List<TemplateItemResponse> items,
    long version) {}
