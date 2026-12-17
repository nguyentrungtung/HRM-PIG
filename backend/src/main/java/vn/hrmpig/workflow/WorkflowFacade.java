package vn.hrmpig.workflow;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Public entry points of the workflow module for other modules that route approvals through a
 * system request type (ADR-0022).
 */
public interface WorkflowFacade {

  /**
   * Checks whether {@code templateCode} is active and has at least one configured approval step in
   * {@code companyId} (TASK-071).
   *
   * @param companyId target company
   * @param templateCode {@code RequestTypeTemplate} name, e.g. {@code OUTGOING_LETTER}
   * @return {@code true} when active with at least one approval step
   */
  boolean hasConfiguredRoute(UUID companyId, String templateCode);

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

  /**
   * Reads summary fields needed by notification e-mails/messages (TASK-030).
   *
   * @param requestId workflow request id
   * @return request summary when visible to the current tenant, else empty
   */
  Optional<NotificationRequestInfo> notificationRequestInfo(UUID requestId);

  /**
   * Approved leave, statutory leave, business trips, late/early and explanation requests and
   * overtime with a day in {@code [from, to]}, for the timesheet (TASK-036 §3 C). Revoked requests
   * are not approved any more, so they drop out.
   *
   * @param companyId the company
   * @param from first day
   * @param to last day
   * @return the requests, oldest first
   */
  List<ApprovedRequest> approvedRequests(UUID companyId, LocalDate from, LocalDate to);

  /**
   * Requests still waiting for a decision with a day in {@code [from, to]} (TASK-036 AC34): a month
   * should not close while they are open.
   *
   * @param companyId the company
   * @param from first day
   * @param to last day
   * @return the requests, oldest first
   */
  List<PendingRequest> pendingRequests(UUID companyId, LocalDate from, LocalDate to);

  /**
   * Read-only summary of open requests ({@code PENDING}, {@code IN_REVIEW}) visible to the caller
   * for the HR dashboard (US-48).
   */
  PendingRequestsSummary pendingSummary(PendingRequestsQuery query);

  /** Query parameters for {@link #pendingSummary(PendingRequestsQuery)}. */
  record PendingRequestsQuery(Set<UUID> companyIds, Set<UUID> unitFilter, int limit) {}

  /** Summary of open requests visible to the caller on the HR dashboard. */
  record PendingRequestsSummary(
      boolean accessible, long totalCount, List<PendingRequestSummaryItem> items) {}

  /** One open request shown on the HR dashboard, oldest submitted first. */
  record PendingRequestSummaryItem(
      UUID requestId,
      UUID employeeId,
      String submitterName,
      String typeName,
      String status,
      LocalDate fromDate,
      LocalDate toDate,
      Instant submittedAt) {}

  /**
   * An approved request as the timesheet sees it.
   *
   * @param requestId the request
   * @param employeeId who sent it
   * @param templateCode {@code ANNUAL_LEAVE}, {@code BUSINESS_TRIP}, {@code LATE_EARLY} …
   * @param from first day
   * @param to last day (= {@code from} for one-day requests)
   * @param fromHalf the half the first day starts with, or {@code null} = the whole day
   * @param toHalf the half the last day ends with, or {@code null} = the whole day
   * @param kind the "kind" value (statutory leave kind, "Đi muộn" / "Về sớm"), or {@code null}
   * @param hours approved overtime hours, or {@code null}
   */
  record ApprovedRequest(
      UUID requestId,
      UUID employeeId,
      String templateCode,
      LocalDate from,
      LocalDate to,
      WorkdayCalendarPort.Half fromHalf,
      WorkdayCalendarPort.Half toHalf,
      String kind,
      BigDecimal hours) {}

  /** A request still waiting for a decision (TASK-036 AC34). */
  record PendingRequest(
      UUID requestId,
      UUID employeeId,
      String submitterName,
      String typeName,
      LocalDate from,
      LocalDate to) {}

  /** Result of {@link #submitSystemRequest}. */
  record SubmittedRequest(UUID requestId, boolean approvedImmediately, List<StepInfo> steps) {}

  /** Summary of a workflow request and its steps. */
  record SystemRequestInfo(
      UUID requestId,
      String status,
      Integer currentStep,
      String rejectionReason,
      List<StepInfo> steps) {}

  /** Summary of a workflow request for notifications (TASK-030). */
  record NotificationRequestInfo(
      UUID requestId,
      UUID companyId,
      String typeName,
      String submitterName,
      String status,
      Integer currentStep,
      String rejectionReason) {}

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
