package vn.hrmpig.calendar.internal.service;

import jakarta.persistence.EntityManager;
import java.util.Set;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.tenant.CurrentTenant;
import vn.hrmpig.shared.tenant.TenantContext;
import vn.hrmpig.shared.tenant.TenantSessions;
import vn.hrmpig.workflow.RequestDecided;

/**
 * Applies final {@link RequestDecided} outcomes to room bookings after commit, inside the listener
 * transaction with tenant filters and RLS set (ADR-0005, US-41).
 */
@Component
class RoomBookingWorkflowListener {

  private final RoomBookingApprovalFlow approvals;
  private final OrganizationFacade orgs;
  private final CurrentTenant tenant;
  private final EntityManager entityManager;

  RoomBookingWorkflowListener(
      RoomBookingApprovalFlow approvals,
      OrganizationFacade orgs,
      CurrentTenant tenant,
      EntityManager entityManager) {
    this.approvals = approvals;
    this.orgs = orgs;
    this.tenant = tenant;
    this.entityManager = entityManager;
  }

  @ApplicationModuleListener
  void on(RequestDecided event) {
    if (event.outcome() == RequestDecided.Outcome.STEP_APPROVED) {
      return;
    }
    TenantContext context = TenantContext.companies(orgs.groupId(), Set.of(event.companyId()));
    tenant.runAs(
        context,
        () -> {
          TenantSessions.apply(entityManager, context);
          approvals.handleWorkflowDecision(event);
        });
  }
}
