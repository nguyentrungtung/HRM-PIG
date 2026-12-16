package vn.hrmpig.workflow.internal.service;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.workflow.WorkflowFacade;
import vn.hrmpig.workflow.internal.dto.RequestApproverResponse;
import vn.hrmpig.workflow.internal.dto.RequestResponse;
import vn.hrmpig.workflow.internal.dto.RequestStepResponse;
import vn.hrmpig.workflow.internal.entity.RequestStatus;
import vn.hrmpig.workflow.internal.entity.RequestTypeStatus;
import vn.hrmpig.workflow.internal.entity.RequestTypeTemplate;
import vn.hrmpig.workflow.internal.entity.StepState;
import vn.hrmpig.workflow.internal.repository.RequestRepository;
import vn.hrmpig.workflow.internal.repository.RequestTypeRepository;

/** Delegates {@link WorkflowFacade} to internal workflow services. */
@Service
class WorkflowFacadeImpl implements WorkflowFacade {

  private final RequestService requestService;
  private final RequestDecisionService decisionService;
  private final RequestRepository requests;
  private final RequestTypeRepository requestTypes;
  private final ApprovedRequestReader approved;
  private final WorkflowGuard guard;

  WorkflowFacadeImpl(
      RequestService requestService,
      RequestDecisionService decisionService,
      RequestRepository requests,
      RequestTypeRepository requestTypes,
      ApprovedRequestReader approved,
      WorkflowGuard guard) {
    this.requestService = requestService;
    this.decisionService = decisionService;
    this.requests = requests;
    this.requestTypes = requestTypes;
    this.approved = approved;
    this.guard = guard;
  }

  @Override
  @Transactional(readOnly = true)
  public List<ApprovedRequest> approvedRequests(UUID companyId, LocalDate from, LocalDate to) {
    return approved.read(companyId, from, to);
  }

  @Override
  @Transactional(readOnly = true)
  public List<PendingRequest> pendingRequests(UUID companyId, LocalDate from, LocalDate to) {
    return approved.pending(companyId, from, to);
  }

  @Override
  @Transactional(readOnly = true)
  public boolean hasConfiguredRoute(UUID companyId, String templateCode) {
    RequestTypeTemplate template = RequestTypeTemplate.valueOf(templateCode);
    return requestTypes
        .findByCompanyIdAndTemplateCode(companyId, template)
        .filter(type -> type.getStatus() == RequestTypeStatus.ACTIVE)
        .map(type -> !type.getSteps().isEmpty())
        .orElse(false);
  }

  @Override
  @Transactional(readOnly = true)
  public PendingRequestsSummary pendingSummary(PendingRequestsQuery query) {
    return approved.pendingSummary(query, guard.caller());
  }

  @Override
  @Transactional
  public SubmittedRequest submitSystemRequest(
      UUID companyId,
      UUID submitterAccountId,
      String templateCode,
      Map<String, String> systemValues) {
    RequestTypeTemplate template = RequestTypeTemplate.valueOf(templateCode);
    RequestResponse response =
        requestService.submitForSystem(companyId, submitterAccountId, template, systemValues);
    return new SubmittedRequest(
        response.id(), response.status() == RequestStatus.APPROVED, toStepInfos(response.steps()));
  }

  @Override
  @Transactional
  public void cancelSystemRequest(UUID requestId, UUID actorAccountId) {
    decisionService.cancelSystem(requestId, actorAccountId);
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<SystemRequestInfo> requestInfo(UUID requestId) {
    return requests
        .findById(requestId)
        .map(r -> {
          RequestResponse response = RequestMapper.toResponse(r, null);
          String rejectionReason =
              response.steps().stream()
                  .filter(s -> s.state() == StepState.REJECTED && s.reason() != null)
                  .map(RequestStepResponse::reason)
                  .findFirst()
                  .orElse(null);
          return new SystemRequestInfo(
              response.id(),
              response.status().name(),
              response.currentStep(),
              rejectionReason,
              toStepInfos(response.steps()));
        });
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<NotificationRequestInfo> notificationRequestInfo(UUID requestId) {
    return requests
        .findById(requestId)
        .map(r -> {
          String rejectionReason =
              r.getSteps().stream()
                  .filter(s -> s.getState() == StepState.REJECTED && s.getReason() != null)
                  .map(vn.hrmpig.workflow.internal.entity.RequestStep::getReason)
                  .findFirst()
                  .orElse(null);
          return new NotificationRequestInfo(
              r.getId(),
              r.getCompanyId(),
              r.getTypeName(),
              r.getSubmitterName(),
              r.getStatus().name(),
              r.getCurrentStep(),
              rejectionReason);
        });
  }

  private static List<StepInfo> toStepInfos(List<RequestStepResponse> steps) {
    return steps.stream()
        .map(s ->
            new StepInfo(
                s.position(),
                s.kind().name(),
                s.state().name(),
                s.approvers().stream()
                    .map(RequestApproverResponse::name)
                    .filter(Objects::nonNull)
                    .toList(),
                s.decidedByName(),
                s.decidedAt(),
                s.reason()))
        .toList();
  }
}
