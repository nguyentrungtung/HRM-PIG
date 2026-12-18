package vn.hrmpig.payroll.internal.service;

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
 * Listens for {@link RequestDecided} outbox events and transitions linked payroll runs on the
 * active listener transaction via {@link TenantSessions#apply} (AC4, AC7).
 */
@Component
class PayrollWorkflowListener {

  private final PayrollRunService runService;
  private final OrganizationFacade orgs;
  private final CurrentTenant tenant;
  private final EntityManager entityManager;

  PayrollWorkflowListener(
      PayrollRunService runService,
      OrganizationFacade orgs,
      CurrentTenant tenant,
      EntityManager entityManager) {
    this.runService = runService;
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
          runService.handleWorkflowDecision(event);
        });
  }
}
