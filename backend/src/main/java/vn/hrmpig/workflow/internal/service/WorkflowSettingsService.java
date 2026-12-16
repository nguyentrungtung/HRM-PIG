package vn.hrmpig.workflow.internal.service;

import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.identity.Action;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;
import vn.hrmpig.workflow.internal.dto.UpdateWorkflowSettingsRequest;
import vn.hrmpig.workflow.internal.dto.WorkflowSettingsResponse;

/** Reads and updates company-level approval reminder settings (US-16, BR-19). */
@Service
public class WorkflowSettingsService {

  private final OrganizationFacade organization;
  private final WorkflowGuard guard;

  WorkflowSettingsService(OrganizationFacade organization, WorkflowGuard guard) {
    this.organization = organization;
    this.guard = guard;
  }

  /** Current reminder threshold (hours) for {@code companyId}. */
  @Transactional(readOnly = true)
  public WorkflowSettingsResponse get(UUID companyId) {
    if (!organization.companyVisible(companyId)) {
      throw new BusinessException(CommonErrorCode.NOT_FOUND, "Company not found");
    }
    guard.checkConfigure(companyId, Action.VIEW);
    int hours =
        organization
            .approvalReminderHours(companyId)
            .orElseThrow(
                () -> new BusinessException(CommonErrorCode.NOT_FOUND, "Company not found"));
    return new WorkflowSettingsResponse(hours);
  }

  /** Updates the approval reminder threshold (1..168 hours) for {@code companyId}. */
  @Transactional
  public WorkflowSettingsResponse update(UUID companyId, UpdateWorkflowSettingsRequest body) {
    if (!organization.companyVisible(companyId)) {
      throw new BusinessException(CommonErrorCode.NOT_FOUND, "Company not found");
    }
    guard.checkConfigure(companyId, Action.UPDATE);
    return new WorkflowSettingsResponse(
        organization.updateApprovalReminderHours(companyId, body.approvalReminderHours()));
  }
}
