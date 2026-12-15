package vn.hrmpig.workflow.internal.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Create a request type, or replace one (US-11, US-12).
 *
 * @param name unique in the company, case ignored
 * @param description shown to submitters
 * @param fields at most 30, in order
 * @param steps at most 10, in order; an active type needs at least one
 * @param monthlyQuota requests a month per employee before new ones are tagged; null = none
 * @param version the version the editor saw; required on update
 */
public record RequestTypeRequest(
    @NotBlank @Size(max = 100) String name,
    @Size(max = 5000) String description,
    @NotNull @Size(max = 30) List<@Valid @NotNull FieldRequest> fields,
    @NotNull @Size(max = 10) List<@Valid @NotNull StepDto> steps,
    @Min(1) @Max(100) Integer monthlyQuota,
    @Min(0) Long version) {}
