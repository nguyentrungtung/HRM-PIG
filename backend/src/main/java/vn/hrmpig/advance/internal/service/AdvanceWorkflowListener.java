package vn.hrmpig.advance.internal.service;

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
 * Listens for {@link RequestDecided} outbox events after commit and updates the linked advance
 * inside the active listener transaction with tenant filters and RLS applied (ADR-0005, ADR-0022).
 */
@Component
class AdvanceWorkflowListener {

  private final AdvanceService advanceService;
  private final OrganizationFacade orgs;
  private final CurrentTenant tenant;
  private final EntityManager entityManager;

  AdvanceWorkflowListener(
      AdvanceService advanceService,
      OrganizationFacade orgs,
      CurrentTenant tenant,
      EntityManager entityManager) {
    this.advanceService = advanceService;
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
          advanceService.handleWorkflowDecision(event);
        });
  }
}
