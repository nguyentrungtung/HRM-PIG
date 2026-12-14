package vn.hrmpig.workflow;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Public entry points of the workflow module for other modules that route approvals through a
 * system request type (ADR-0022).
 */
public interface WorkflowFacade {

  /**
   * Submits a request of a company's {@code templateCode} on behalf of {@code submitterAccountId}
   * using values keyed by field {@code systemKey}.
   *
   * @param companyId target company
   * @param submitterAccountId login account of the submitter
   * @param templateCode {@code RequestTypeTemplate} name, e.g. {@code ADVANCE_PURCHASE}
   * @param systemValues values keyed by {@code systemKey}
   * @return created request id, whether it approved immediately, and the frozen steps
   */
  SubmittedRequest submitSystemRequest(
      UUID companyId,
      UUID submitterAccountId,
      String templateCode,
      Map<String, String> systemValues);

  /**
   * Cancels the linked workflow request if it is still open and owned by {@code actorAccountId}.
   *
   * @param requestId workflow request id
   * @param actorAccountId caller account id
   */
  void cancelSystemRequest(UUID requestId, UUID actorAccountId);

  /**
   * Reads the current status and approval timeline of a workflow request.
   *
   * @param requestId workflow request id
   * @return summary when visible to the current tenant, else empty
   */
  Optional<SystemRequestInfo> requestInfo(UUID requestId);

  /** Result of {@link #submitSystemRequest}. */
  record SubmittedRequest(UUID requestId, boolean approvedImmediately, List<StepInfo> steps) {}

  /** Summary of a workflow request and its steps. */
  record SystemRequestInfo(
      UUID requestId,
      String status,
      Integer currentStep,
      String rejectionReason,
      List<StepInfo> steps) {}

  /** One step in the frozen approval timeline. */
  record StepInfo(
      int position,
      String kind,
      String state,
      List<String> approverNames,
      String decidedByName,
      Instant decidedAt,
      String reason) {}
}
