package vn.hrmpig.workflow.internal.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** Update payload for company workflow reminder settings (US-16). */
public record UpdateWorkflowSettingsRequest(
    @NotNull @Min(1) @Max(168) Integer approvalReminderHours) {}
