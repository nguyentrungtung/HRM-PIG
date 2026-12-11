package vn.hrmpig.workflow.internal.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import vn.hrmpig.workflow.internal.entity.ApproverKind;

/**
 * One step of a route.
 *
 * @param approverKind who approves
 * @param approverEmployeeId the working employee of an {@code EMPLOYEE} step, else {@code null}
 * @param condition when the step applies, or {@code null} for always
 * @param approverName full name of the {@code EMPLOYEE} approver; response only, ignored on input
 */
public record StepDto(
    @NotNull ApproverKind approverKind,
    UUID approverEmployeeId,
    @Valid ConditionDto condition,
    String approverName) {}
