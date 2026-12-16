package vn.hrmpig.workflow.internal.service;

import org.springframework.stereotype.Component;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeProfile;
import vn.hrmpig.workflow.internal.dto.ConditionDto;
import vn.hrmpig.workflow.internal.dto.FieldResponse;
import vn.hrmpig.workflow.internal.dto.RequestTypeResponse;
import vn.hrmpig.workflow.internal.dto.StepDto;
import vn.hrmpig.workflow.internal.entity.RequestType;
import vn.hrmpig.workflow.internal.entity.RouteStep;

/** Entity → response, with the names of named approvers. */
@Component
class RequestTypeMapper {

  private final EmployeeFacade employees;

  RequestTypeMapper(EmployeeFacade employees) {
    this.employees = employees;
  }

  RequestTypeResponse toResponse(RequestType type) {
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
        type.getSteps().stream().map(this::toDto).toList(),
        type.getMonthlyQuota(),
        type.getVersion());
  }

  private StepDto toDto(RouteStep step) {
    String approverName =
        step.getApproverEmployeeId() == null
            ? null
            : employees
                .profile(step.getApproverEmployeeId())
                .map(EmployeeProfile::fullName)
                .orElse(null);
    return new StepDto(
        step.getApproverKind(),
        step.getApproverEmployeeId(),
        step.hasCondition()
            ? new ConditionDto(
                step.getConditionFieldId(), step.getConditionOperator(), step.getConditionValue())
            : null,
        approverName);
  }
}
