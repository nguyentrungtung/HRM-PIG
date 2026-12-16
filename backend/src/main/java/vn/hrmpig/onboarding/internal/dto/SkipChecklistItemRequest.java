package vn.hrmpig.onboarding.internal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Skip a checklist item with a mandatory reason (BR-37, AC5). */
public record SkipChecklistItemRequest(@NotBlank @Size(max = 500) String reason) {}
