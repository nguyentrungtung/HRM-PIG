package vn.hrmpig.workflow.internal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import vn.hrmpig.workflow.internal.entity.ConditionOperator;

/**
 * The condition of a step: the step applies only when it holds (BR-10).
 *
 * @param fieldId a number or select field of the type
 * @param operator comparison; only {@code EQ}/{@code NE} on a select
 * @param value a number, or one of the select's options
 */
public record ConditionDto(
    @NotNull UUID fieldId,
    @NotNull ConditionOperator operator,
    @NotBlank @Size(max = 100) String value) {}
