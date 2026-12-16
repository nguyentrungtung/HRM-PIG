package vn.hrmpig.employee.internal.service;

import java.time.Clock;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;
import vn.hrmpig.employee.EmployeeStatus;
import vn.hrmpig.employee.internal.entity.Employee;
import vn.hrmpig.employee.internal.repository.EmployeeRepository;
import vn.hrmpig.employee.internal.service.assignment.WorkDay;
import vn.hrmpig.identity.AccountCreated;
import vn.hrmpig.identity.IdentityFacade;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;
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
  private final ApplicationEventPublisher events;
  private final Clock clock;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  AccountLinker(
      EmployeeRepository employees,
      IdentityFacade identity,
      OrganizationFacade organization,
      CurrentTenant currentTenant,
      PlatformTransactionManager transactionManager,
      ApplicationEventPublisher events,
      Clock clock) {
    this.events = events;
    this.employees = employees;
    this.identity = identity;
    this.organization = organization;
    this.currentTenant = currentTenant;
    this.clock = clock;
    // own transaction: the group-wide tenant context applies when the connection is taken
    this.transaction = new TransactionTemplate(transactionManager);
    this.transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
  }

  /**
   * After {@code saved} is stored: still unlinked → check again once committed, because an account
   * created concurrently could not see the uncommitted record ({@link #on(LinkPending)}).
   */
  void recheckAfterCommit(Employee saved) {
    if (saved.getAccountId() == null) {
      events.publishEvent(new LinkPending(saved.getId()));
    }
  }

  /** Links an unlinked {@code employee} to the account with its e-mail, if there is one. */
  void link(Employee employee) {
    UUID accountId = identity.accountIdByEmail(employee.getEmail()).orElse(null);
    if (accountId == null) {
      employee.linkAccount(null);
      return;
    }
    if (hasLeft(employee)) {
      throw new BusinessException(
          EmployeeErrorCode.LEAVING_NOT_CANCELLABLE,
          "Cannot link an account to an employee who has already left");
    }
    employee.linkAccount(accountId);
    if (employee.getLeavingOn() != null) {
      identity.scheduleDeactivation(accountId, employee.getLeavingOn());
    }
  }

  /**
   * A new account: link the record with its e-mail, in any company of the group. Runs after the
   * account is committed; a concurrent edit of the record is retried a few times, and any other
   * failure leaves the event in the outbox, resubmitted on restart.
   */
  @Async
  @TransactionalEventListener
  public void on(AccountCreated event) {
    retried(() ->
        employees
            .findByEmailIgnoreCase(event.email())
            .filter(e -> e.getAccountId() == null)
            .ifPresent(e -> {
              if (hasLeft(e)) {
                identity.scheduleDeactivation(event.accountId(), WorkDay.today(clock).minusDays(1));
                return;
              }
              e.linkAccount(event.accountId());
              if (e.getLeavingOn() != null) {
                identity.scheduleDeactivation(event.accountId(), e.getLeavingOn());
              }
            }));
  }

  /**
   * A record saved without a link is committed: link it now if its account exists (idempotent; an
   * existing link is kept).
   */
  @Async
  @TransactionalEventListener
  public void on(LinkPending event) {
    retried(() ->
        employees
            .findById(event.employeeId())
            .filter(e -> e.getAccountId() == null)
            .ifPresent(this::link));
  }

  private boolean hasLeft(Employee employee) {
    return employee.getStatus() == EmployeeStatus.TERMINATED
        || (employee.getLeavingOn() != null
            && WorkDay.today(clock).isAfter(employee.getLeavingOn()));
  }

  private void retried(Runnable work) {
    for (int attempt = 1; ; attempt++) {
      try {
        groupWide(work);
        return;
      } catch (ObjectOptimisticLockingFailureException e) {
        if (attempt >= ATTEMPTS) {
          throw e;
        }
      }
    }
  }

  private void groupWide(Runnable work) {
    currentTenant.runAs(
        TenantContext.wholeGroup(organization.groupId()),
        () -> transaction.executeWithoutResult(status -> work.run()));
  }
}
