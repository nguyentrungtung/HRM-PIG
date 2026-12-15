package vn.hrmpig.workflow.internal.service;

import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.CurrentAccess;
import vn.hrmpig.identity.Feature;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;

/**
 * Who may do what with request types (TASK-026): configuring needs {@code REQUEST_TYPES} rights in
 * the type's company; sending requests ({@code REQUESTS:CREATE}) lets one read the active types.
 */
@Component
class WorkflowGuard {

  private final CurrentAccess currentAccess;

  WorkflowGuard(CurrentAccess currentAccess) {
    this.currentAccess = currentAccess;
  }

  /** The caller; 401 outside an authenticated request. */
  CallerAccess caller() {
    return currentAccess
        .get()
        .orElseThrow(() -> new BusinessException(CommonErrorCode.UNAUTHENTICATED));
  }

  /** Whether the caller may configure ({@code action}) request types of the company. */
  boolean canConfigure(UUID companyId, Action action) {
    return caller().can(companyId, Feature.REQUEST_TYPES, action);
  }

  /** Whether the caller may send requests in the company, so read its active types. */
  boolean canSubmit(UUID companyId) {
    return caller().can(companyId, Feature.REQUESTS, Action.CREATE);
  }

  /** 403 unless the caller may send requests in the company. */
  void checkSubmit(UUID companyId) {
    if (!canSubmit(companyId)) {
      throw new BusinessException(CommonErrorCode.FORBIDDEN, "No right to submit requests");
    }
  }

  /** Whether the caller may read all requests of the company. */
  boolean canViewRequests(UUID companyId) {
    return caller().can(companyId, Feature.REQUESTS, Action.VIEW);
  }

  /** Whether the caller may approve/reject requests in the company. */
  boolean canApprove(UUID companyId) {
    return caller().can(companyId, Feature.REQUESTS, Action.APPROVE);
  }

  /**
   * 403 unless the caller may edit timesheets of the company: revoking an approved request changes
   * the timesheet and the leave balance, so it is HR's (TASK-036 AC36).
   */
  void checkRevoke(UUID companyId) {
    if (!caller().can(companyId, Feature.TIMESHEETS, Action.UPDATE)) {
      throw new BusinessException(CommonErrorCode.FORBIDDEN, "No right to revoke requests");
    }
  }

  /** 403 unless the caller may configure ({@code action}) request types of the company. */
  void checkConfigure(UUID companyId, Action action) {
    if (!canConfigure(companyId, action)) {
      throw new BusinessException(CommonErrorCode.FORBIDDEN, "No right to configure request types");
    }
  }
}
