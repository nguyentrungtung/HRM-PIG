package vn.hrmpig.employee.internal.service.assignment;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import vn.hrmpig.audit.AuditEntry;
import vn.hrmpig.employee.internal.entity.Assignment;
import vn.hrmpig.employee.internal.repository.AssignmentRepository;
import vn.hrmpig.employee.internal.repository.EmployeeRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.tenant.CurrentTenant;
import vn.hrmpig.shared.tenant.TenantContext;

/** Applies transfers whose day has come (TASK-018 Q2); running it twice changes nothing. */
@Component
public class TransferScheduler {

  private static final Logger LOG = LoggerFactory.getLogger(TransferScheduler.class);
  private static final AuditEntry.Actor SYSTEM = new AuditEntry.Actor(null, "system");

  private final AssignmentRepository assignments;
  private final EmployeeRepository employees;
  private final PostMover mover;
  private final OrganizationFacade organization;
  private final CurrentTenant tenant;
  private final TransactionTemplate ownTransaction;
  private final Clock clock;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  TransferScheduler(
      AssignmentRepository assignments,
      EmployeeRepository employees,
      PostMover mover,
      OrganizationFacade organization,
      CurrentTenant tenant,
      PlatformTransactionManager transactionManager,
      Clock clock) {
    this.assignments = assignments;
    this.employees = employees;
    this.mover = mover;
    this.organization = organization;
    this.tenant = tenant;
    // own transaction: the group-wide tenant context applies when the connection is taken
    this.ownTransaction = new TransactionTemplate(transactionManager);
    this.ownTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    this.clock = clock;
  }

  /** Daily run (default 00:05 Vietnam time) under ShedLock. */
  @Scheduled(cron = "${app.employee.transfer-cron:0 5 0 * * *}", zone = WorkDay.ZONE)
  @SchedulerLock(
      name = "employee:transfer-apply",
      lockAtMostFor = "PT10M",
      lockAtLeastFor = "PT10S")
  public void scheduledRun() {
    applyDueTransfers(WorkDay.today(clock));
  }

  /**
   * Moves every employee whose main post on {@code today} differs from the record.
   *
   * @param today the day to apply
   * @return number of records moved
   */
  public int applyDueTransfers(LocalDate today) {
    Integer moved =
        tenant.callAs(
            TenantContext.wholeGroup(organization.groupId()),
            () -> ownTransaction.execute(status -> apply(today)));
    int count = moved == null ? 0 : moved;
    if (count > 0) {
      LOG.info("Applied {} transfer(s) due on {}", count, today);
    }
    return count;
  }

  private int apply(LocalDate today) {
    List<Assignment> due = assignments.findDuePrimaries(today);
    int moved = 0;
    for (Assignment row : due) {
      boolean changed =
          employees
              .findLockedById(row.getEmployeeId())
              .map(e -> mover.move(e, row, SYSTEM))
              .orElse(false);
      if (changed) {
        moved++;
      }
    }
    return moved;
  }
}
