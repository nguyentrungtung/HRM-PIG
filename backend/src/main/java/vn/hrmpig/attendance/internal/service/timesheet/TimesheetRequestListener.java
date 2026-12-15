package vn.hrmpig.attendance.internal.service.timesheet;

import java.util.Set;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.tenant.CurrentTenant;
import vn.hrmpig.shared.tenant.TenantContext;
import vn.hrmpig.workflow.RequestDecided;

/**
 * Computes the submitter's draft days again once a request is approved or revoked (TASK-036 AC15,
 * AC36), after commit, inside a tenant-scoped transaction (ADR-0005).
 */
@Component
class TimesheetRequestListener {

  private final TimesheetService timesheets;
  private final EmployeeFacade employees;
  private final OrganizationFacade organization;
  private final CurrentTenant tenant;
  private final TransactionTemplate tx;

  TimesheetRequestListener(
      TimesheetService timesheets,
      EmployeeFacade employees,
      OrganizationFacade organization,
      CurrentTenant tenant,
      PlatformTransactionManager txManager) {
    this.timesheets = timesheets;
    this.employees = employees;
    this.organization = organization;
    this.tenant = tenant;
    this.tx = new TransactionTemplate(txManager);
    this.tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
  }

  @ApplicationModuleListener
  void on(RequestDecided event) {
    if (event.outcome() != RequestDecided.Outcome.APPROVED
        && event.outcome() != RequestDecided.Outcome.REVOKED) {
      return;
    }
    TenantContext context =
        TenantContext.companies(organization.groupId(), Set.of(event.companyId()));
    tenant.runAs(
        context,
        () ->
            tx.executeWithoutResult(s ->
                employees
                    .profileByAccount(event.submitterAccountId())
                    .filter(p -> event.companyId().equals(p.companyId()))
                    .ifPresent(p -> timesheets.recomputeEmployee(event.companyId(), p.id()))));
  }
}
