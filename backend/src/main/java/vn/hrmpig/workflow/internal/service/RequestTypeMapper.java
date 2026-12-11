package vn.hrmpig.workflow.internal.service;

import vn.hrmpig.workflow.internal.dto.ConditionDto;
import vn.hrmpig.workflow.internal.dto.FieldResponse;
import vn.hrmpig.workflow.internal.dto.RequestTypeResponse;
import vn.hrmpig.workflow.internal.dto.StepDto;
import vn.hrmpig.workflow.internal.entity.RequestType;
import vn.hrmpig.workflow.internal.entity.RouteStep;

/** Entity → response. */
final class RequestTypeMapper {

  private RequestTypeMapper() {}

  static RequestTypeResponse toResponse(RequestType type) {
    return new RequestTypeResponse(
        type.getId(),
        type.getCompanyId(),
        type.getTemplateCode(),
        type.getName(),
        type.getDescription(),
        type.getStatus(),
        type.getFields().stream()
            .map(f ->
                new FieldResponse(
                    f.getFieldId(),
                    f.getLabel(),
                    f.getType(),
                    f.isRequired(),
                    f.getOptions(),
                    f.isSystem()))
            .toList(),
        type.getSteps().stream().map(RequestTypeMapper::toDto).toList(),
        type.getVersion());
  }

  static StepDto toDto(RouteStep step) {
    return new StepDto(
        step.getApproverKind(),
        step.getApproverEmployeeId(),
        step.hasCondition()
            ? new ConditionDto(
                step.getConditionFieldId(), step.getConditionOperator(), step.getConditionValue())
            : null);
  }
}
