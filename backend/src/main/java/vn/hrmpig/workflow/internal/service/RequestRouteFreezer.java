package vn.hrmpig.workflow.internal.service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.hrmpig.employee.EmployeeProfile;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.workflow.internal.entity.RequestApprover;
import vn.hrmpig.workflow.internal.entity.RequestStep;
import vn.hrmpig.workflow.internal.entity.RequestType;
import vn.hrmpig.workflow.internal.entity.StepState;

/** Resolves and freezes the approval route of a request when it is sent (ADR-0021). */
@Component
class RequestRouteFreezer {

  private final ApproverResolver resolver;

  RequestRouteFreezer(ApproverResolver resolver) {
    this.resolver = resolver;
  }

  record FrozenRoute(
      List<RequestStep> steps,
      List<RequestApprover> approvers,
      Integer firstOpenStep,
      Set<UUID> firstApproverAccounts) {}

  FrozenRoute freeze(RequestType type, EmployeeProfile submitter, Map<UUID, String> values) {
    List<ApproverResolver.ResolvedStep> resolved = resolver.resolve(type, submitter, values);
    List<RequestStep> steps = new ArrayList<>(resolved.size());
    List<RequestApprover> approvers = new ArrayList<>();
    Integer firstOpen = null;
    Set<UUID> firstApprovers = new LinkedHashSet<>();

    for (ApproverResolver.ResolvedStep step : resolved) {
      if (step.outcome() == ApproverResolver.Outcome.UNASSIGNED) {
        throw new BusinessException(
            WorkflowErrorCode.NO_APPROVER,
            "No approver can be assigned to step " + step.position(),
            Map.of("step", step.position()));
      }
      StepState state = stepState(step, firstOpen == null);
      if (state == StepState.PENDING) {
        firstOpen = step.position();
        step.approvers().forEach(a -> firstApprovers.add(a.accountId()));
      }
      steps.add(new RequestStep(step.kind(), state, step.note().name(), step.companyHr()));
      for (ApproverResolver.Approver approver : step.approvers()) {
        approvers.add(
            new RequestApprover(
                step.position(), approver.accountId(), approver.employeeId(), approver.name()));
      }
    }
    return new FrozenRoute(steps, approvers, firstOpen, Set.copyOf(firstApprovers));
  }

  private static StepState stepState(ApproverResolver.ResolvedStep step, boolean noneOpenYet) {
    if (step.outcome() == ApproverResolver.Outcome.SKIPPED) {
      return StepState.SKIPPED;
    }
    return noneOpenYet ? StepState.PENDING : StepState.WAITING;
  }
}
