package vn.hrmpig.employee.internal.service;

import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;
import vn.hrmpig.employee.internal.entity.Employee;
import vn.hrmpig.employee.internal.repository.EmployeeRepository;
import vn.hrmpig.identity.AccountCreated;
import vn.hrmpig.identity.IdentityFacade;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.tenant.CurrentTenant;
import vn.hrmpig.shared.tenant.TenantContext;

/**
 * Links a record to the login account with the same e-mail (TASK-017 AC8): when an unlinked record
 * is saved, and when an account is created later. An existing link is never moved by an edit.
 * E-mails are unique for accounts (system) and for records (group), so the link is never ambiguous.
 */
@Component
class AccountLinker {

  private static final int ATTEMPTS = 3;

  private final EmployeeRepository employees;
  private final IdentityFacade identity;
  private final OrganizationFacade organization;
  private final CurrentTenant currentTenant;
  private final TransactionTemplate transaction;

  AccountLinker(
      EmployeeRepository employees,
      IdentityFacade identity,
      OrganizationFacade organization,
      CurrentTenant currentTenant,
      PlatformTransactionManager transactionManager) {
    this.employees = employees;
    this.identity = identity;
    this.organization = organization;
    this.currentTenant = currentTenant;
    // own transaction: the group-wide tenant context applies when the connection is taken
    this.transaction = new TransactionTemplate(transactionManager);
    this.transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
  }

  /** Links an unlinked {@code employee} to the account with its e-mail, if there is one. */
  void link(Employee employee) {
    employee.linkAccount(identity.accountIdByEmail(employee.getEmail()).orElse(null));
  }

  /**
   * A new account: link the record with its e-mail, in any company of the group. Runs after the
   * account is committed; a concurrent edit of the record is retried a few times, and any other
   * failure leaves the event in the outbox, resubmitted on restart.
   */
  @Async
  @TransactionalEventListener
  public void on(AccountCreated event) {
    for (int attempt = 1; ; attempt++) {
      try {
        linkOnce(event);
        return;
      } catch (ObjectOptimisticLockingFailureException e) {
        if (attempt >= ATTEMPTS) {
          throw e;
        }
      }
    }
  }

  private void linkOnce(AccountCreated event) {
    currentTenant.runAs(
        TenantContext.wholeGroup(organization.groupId()),
        () ->
            transaction.executeWithoutResult(status ->
                employees
                    .findByEmailIgnoreCase(event.email())
                    .filter(e -> e.getAccountId() == null)
                    .ifPresent(e -> e.linkAccount(event.accountId()))));
  }
}
