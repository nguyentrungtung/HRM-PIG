package vn.hrmpig.employee.internal.service;

import java.util.Optional;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import vn.hrmpig.employee.EmployeeStatus;
import vn.hrmpig.employee.internal.repository.EmployeeRepository;
import vn.hrmpig.identity.EmployeeLeavingLookup;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.tenant.CurrentTenant;
import vn.hrmpig.shared.tenant.TenantContext;

/** Group-wide lookup of employee leaving state for {@code identity} (BR-41, TASK-078). */
@Component
class EmployeeLeavingLookupImpl implements EmployeeLeavingLookup {

  private final EmployeeRepository employees;
  private final OrganizationFacade organization;
  private final CurrentTenant currentTenant;
  private final TransactionTemplate tx;

  EmployeeLeavingLookupImpl(
      EmployeeRepository employees,
      OrganizationFacade organization,
      CurrentTenant currentTenant,
      PlatformTransactionManager tm) {
    this.employees = employees;
    this.organization = organization;
    this.currentTenant = currentTenant;
    this.tx = new TransactionTemplate(tm);
    this.tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    this.tx.setReadOnly(true);
  }

  @Override
  public Optional<LeavingState> findByEmail(String email) {
    if (email == null || email.isBlank()) {
      return Optional.empty();
    }
    return currentTenant.callAs(
        TenantContext.wholeGroup(organization.groupId()),
        () ->
            tx.execute(s ->
                employees
                    .findByEmailIgnoreCase(email.strip())
                    .map(e ->
                        new LeavingState(
                            e.getStatus() == EmployeeStatus.TERMINATED, e.getLeavingOn()))));
  }
}
