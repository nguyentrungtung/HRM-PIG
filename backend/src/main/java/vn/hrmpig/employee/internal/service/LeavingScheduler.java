package vn.hrmpig.employee.internal.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import vn.hrmpig.audit.AuditAction;
import vn.hrmpig.audit.AuditEntry;
import vn.hrmpig.audit.AuditFacade;
import vn.hrmpig.employee.EmployeeTerminated;
import vn.hrmpig.employee.internal.entity.Employee;
import vn.hrmpig.employee.internal.entity.EmployeeField;
import vn.hrmpig.employee.internal.repository.EmployeeRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.tenant.CurrentTenant;
import vn.hrmpig.shared.tenant.TenantContext;

/**
 * Marks employees whose last working day has passed as left (BR-41, TASK-023 Q3); running it twice
 * changes nothing. Their login accounts are locked by the identity module's own job.
 */
@Component
public class LeavingScheduler {

  private static final Logger LOG = LoggerFactory.getLogger(LeavingScheduler.class);
  private static final String ZONE = "Asia/Ho_Chi_Minh";
  private static final AuditEntry.Actor SYSTEM = new AuditEntry.Actor(null, "system");

  private final EmployeeRepository employees;
  private final AuditFacade audit;
  private final OrganizationFacade organization;
  private final CurrentTenant tenant;
  private final TransactionTemplate ownTransaction;
  private final ApplicationEventPublisher events;
  private final Clock clock;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  LeavingScheduler(
      EmployeeRepository employees,
      AuditFacade audit,
      OrganizationFacade organization,
      CurrentTenant tenant,
      PlatformTransactionManager transactionManager,
      ApplicationEventPublisher events,
      Clock clock) {
    this.employees = employees;
    this.audit = audit;
    this.organization = organization;
    this.tenant = tenant;
    // own transaction: the group-wide tenant context applies when the connection is taken
    this.ownTransaction = new TransactionTemplate(transactionManager);
    this.ownTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    this.events = events;
    this.clock = clock;
  }

  /** Daily run (default 00:05 Vietnam time) under ShedLock. */
  @Scheduled(cron = "${app.employee.leaving-cron:0 5 0 * * *}", zone = ZONE)
  @SchedulerLock(name = "employee:leaving-apply", lockAtMostFor = "PT10M", lockAtLeastFor = "PT10S")
  public void scheduledRun() {
    applyDue(LocalDate.now(clock.withZone(ZoneId.of(ZONE))));
  }

  /**
   * Marks as left every working employee whose last working day is before {@code today}.
   *
   * @param today the current day (Vietnam time)
   * @return number of records changed
   */
  public int applyDue(LocalDate today) {
    Integer left =
        tenant.callAs(
            TenantContext.wholeGroup(organization.groupId()),
            () -> ownTransaction.execute(status -> apply(today)));
    int count = left == null ? 0 : left;
    if (count > 0) {
      LOG.info("{} employee(s) left before {}", count, today);
    }
    return count;
  }

  private int apply(LocalDate today) {
    List<Employee> due = employees.findLeftBefore(today);
    for (Employee employee : due) {
      employee.leave();
      audit.record(
          new AuditEntry(
              employee.getCompanyId(),
              SYSTEM,
              AuditAction.UPDATE,
              EmployeeAuditor.ENTITY_TYPE,
              employee.getId(),
              List.of(EmployeeField.STATUS.name())));
      events.publishEvent(
          new EmployeeTerminated(
              employee.getGroupId(), employee.getCompanyId(), employee.getId(), today));
    }
    return due.size();
  }
}
