package vn.hrmpig.workflow.internal.service;

import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeProfile;
import vn.hrmpig.identity.Action;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.workflow.internal.dto.PreviewStepResponse;
import vn.hrmpig.workflow.internal.dto.RouteApproverResponse;
import vn.hrmpig.workflow.internal.dto.RoutePreviewRequest;
import vn.hrmpig.workflow.internal.dto.RoutePreviewResponse;
import vn.hrmpig.workflow.internal.entity.RequestType;

/** Who would approve a request of an employee, resolved as sending would (AC4–AC10). */
@Service
public class RoutePreviewService {

  private final RequestTypeService types;
  private final WorkflowGuard guard;
  private final EmployeeFacade employees;
  private final ApproverResolver resolver;
  private final DelegationResolver delegations;

  RoutePreviewService(
      RequestTypeService types,
      WorkflowGuard guard,
      EmployeeFacade employees,
      ApproverResolver resolver,
      DelegationResolver delegations) {
    this.types = types;
    this.guard = guard;
    this.employees = employees;
    this.resolver = resolver;
    this.delegations = delegations;
  }

  /**
   * The route of a request of the type sent by the employee; stores nothing.
   *
   * @param typeId request type
   * @param request the would-be submitter and field values
   * @return one entry per configured step
   */
  @Transactional(readOnly = true)
  public RoutePreviewResponse preview(UUID typeId, RoutePreviewRequest request) {
    RequestType type = types.load(typeId);
    guard.checkConfigure(type.getCompanyId(), Action.VIEW);
    EmployeeProfile submitter =
        employees
            .profile(request.employeeId())
            .filter(EmployeeProfile::working)
            .filter(p -> p.companyId().equals(type.getCompanyId()))
            .orElseThrow(() ->
                new BusinessException(
                    WorkflowErrorCode.INVALID_EMPLOYEE,
                    "Not a working employee of the type's company"));
    Map<UUID, String> values = request.values() == null ? Map.of() : request.values();
    return new RoutePreviewResponse(
        resolver.resolve(type, submitter, values).stream()
            .map(step -> toResponse(step, type.getCompanyId(), submitter.accountId()))
            .toList());
  }

  private PreviewStepResponse toResponse(
      ApproverResolver.ResolvedStep step, UUID companyId, UUID submitterAccountId) {
    return new PreviewStepResponse(
        step.position(),
        step.kind(),
        step.outcome().name(),
        step.note().name(),
        step.companyHr(),
        delegations
            .apply(companyId, submitterAccountId, step.companyHr(), step.approvers())
            .stream()
            .map(a ->
                new RouteApproverResponse(
                    a.accountId(),
                    a.employeeId(),
                    a.name(),
                    a.delegatedFromAccountId(),
                    a.delegatedFromName()))
            .toList());
  }
}
