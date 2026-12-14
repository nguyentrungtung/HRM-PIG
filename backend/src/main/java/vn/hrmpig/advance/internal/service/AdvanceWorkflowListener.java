package vn.hrmpig.advance.internal.service;

import java.util.Set;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.tenant.CurrentTenant;
import vn.hrmpig.shared.tenant.TenantContext;
import vn.hrmpig.workflow.RequestDecided;

/**
 * Listens for {@link RequestDecided} outbox events after commit and updates the linked advance
 * inside an explicit tenant-scoped transaction (ADR-0005, ADR-0022).
 */
@Component
class AdvanceWorkflowListener {

  private final AdvanceService advanceService;
  private final OrganizationFacade orgs;
  private final CurrentTenant tenant;
  private final TransactionTemplate tx;

  AdvanceWorkflowListener(
      AdvanceService advanceService,
      OrganizationFacade orgs,
      CurrentTenant tenant,
      PlatformTransactionManager txManager) {
    this.advanceService = advanceService;
    this.orgs = orgs;
    this.tenant = tenant;
    this.tx = new TransactionTemplate(txManager);
    this.tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
  }

  @ApplicationModuleListener
  void on(RequestDecided event) {
    if (event.outcome() == RequestDecided.Outcome.STEP_APPROVED) {
      return;
    }
    TenantContext context = TenantContext.companies(orgs.groupId(), Set.of(event.companyId()));
    tenant.runAs(
        context, () -> tx.executeWithoutResult(s -> advanceService.handleWorkflowDecision(event)));
  }
}
