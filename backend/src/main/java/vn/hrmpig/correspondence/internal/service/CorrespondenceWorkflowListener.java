package vn.hrmpig.correspondence.internal.service;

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
 * Listens for {@link RequestDecided} outbox events and delegates to {@link
 * OutgoingCorrespondenceService} on the active listener transaction with tenant filters and RLS
 * bound via {@link TenantSessions#apply} (no nested {@code REQUIRES_NEW}).
 */
@Component
class CorrespondenceWorkflowListener {

  private final OutgoingCorrespondenceService outgoingService;
  private final OrganizationFacade orgs;
  private final CurrentTenant tenant;
  private final EntityManager entityManager;

  CorrespondenceWorkflowListener(
      OutgoingCorrespondenceService outgoingService,
      OrganizationFacade orgs,
      CurrentTenant tenant,
      EntityManager entityManager) {
    this.outgoingService = outgoingService;
    this.orgs = orgs;
    this.tenant = tenant;
    this.entityManager = entityManager;
  }

  @ApplicationModuleListener
  void on(RequestDecided event) {
    if (event.outcome() == RequestDecided.Outcome.STEP_APPROVED
        || event.outcome() == RequestDecided.Outcome.REVOKED) {
      return;
    }
    TenantContext context = TenantContext.companies(orgs.groupId(), Set.of(event.companyId()));
    tenant.runAs(
        context,
        () -> {
          TenantSessions.apply(entityManager, context);
          outgoingService.handleWorkflowDecision(event);
        });
  }
}
