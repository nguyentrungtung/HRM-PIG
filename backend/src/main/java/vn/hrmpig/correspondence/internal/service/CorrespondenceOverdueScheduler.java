package vn.hrmpig.correspondence.internal.service;

import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import vn.hrmpig.correspondence.CorrespondenceOverdue;
import vn.hrmpig.correspondence.internal.entity.AssignmentStatus;
import vn.hrmpig.correspondence.internal.entity.CorrespondenceAssignment;
import vn.hrmpig.correspondence.internal.repository.CorrespondenceAssignmentRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.tenant.CurrentTenant;
import vn.hrmpig.shared.tenant.TenantContext;
import vn.hrmpig.shared.tenant.TenantSessions;

/**
 * Daily scan at 08:00 {@code Asia/Ho_Chi_Minh} under ShedLock that emits {@link
 * CorrespondenceOverdue} once per overdue incoming assignment (AC3, Question 2).
 */
@Service
public class CorrespondenceOverdueScheduler {

  private static final Logger LOG = LoggerFactory.getLogger(CorrespondenceOverdueScheduler.class);

  private final CorrespondenceAssignmentRepository assignments;
  private final OrganizationFacade orgs;
  private final CurrentTenant tenant;
  private final ApplicationEventPublisher events;
  private final TransactionTemplate ownTx;
  private final EntityManager entityManager;
  private final Clock clock;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  CorrespondenceOverdueScheduler(
      CorrespondenceAssignmentRepository assignments,
      OrganizationFacade orgs,
      CurrentTenant tenant,
      ApplicationEventPublisher events,
      PlatformTransactionManager txManager,
      EntityManager entityManager,
      Clock clock) {
    this.assignments = assignments;
    this.orgs = orgs;
    this.tenant = tenant;
    this.events = events;
    this.ownTx = new TransactionTemplate(txManager);
    this.ownTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    this.entityManager = entityManager;
    this.clock = clock;
  }

  /** Daily scheduled scan at 08:00 Vietnam time under ShedLock. */
  @Scheduled(cron = "${app.correspondence.overdue-cron:0 0 8 * * *}", zone = "Asia/Ho_Chi_Minh")
  @SchedulerLock(name = "correspondence:overdue", lockAtMostFor = "PT4M", lockAtLeastFor = "PT10S")
  public void scheduledRun() {
    LocalDate today = clock.instant().atZone(CorrespondenceRules.VN_ZONE).toLocalDate();
    scanOverdue(today);
  }

  /** Scans pending overdue assignments before {@code today} and reminds each one once. */
  public int scanOverdue(LocalDate today) {
    TenantContext wholeGroup = TenantContext.wholeGroup(orgs.groupId());
    List<UUID> candidateIds =
        tenant.callAs(
            wholeGroup,
            () ->
                ownTx.execute(s -> {
                  TenantSessions.apply(entityManager, wholeGroup);
                  return assignments.findOverdueCandidateIds(today);
                }));
    if (candidateIds == null || candidateIds.isEmpty()) {
      return 0;
    }
    int sent = 0;
    for (UUID id : candidateIds) {
      try {
        Boolean reminded =
            tenant.callAs(
                wholeGroup,
                () ->
                    ownTx.execute(s -> {
                      TenantSessions.apply(entityManager, wholeGroup);
                      return remindIfOverdue(id, today);
                    }));
        if (Boolean.TRUE.equals(reminded)) {
          sent++;
        }
      } catch (RuntimeException ex) {
        LOG.warn("Failed overdue correspondence reminder for assignment {}", id, ex);
      }
    }
    return sent;
  }

  private boolean remindIfOverdue(UUID assignmentId, LocalDate today) {
    CorrespondenceAssignment assignment =
        assignments.findForUpdateSkipLockedById(assignmentId).orElse(null);
    if (assignment == null
        || assignment.getStatus() != AssignmentStatus.PENDING
        || assignment.getRemindedAt() != null
        || !assignment.getDueDate().isBefore(today)) {
      return false;
    }
    assignment.markReminded(clock.instant());
    assignments.saveAndFlush(assignment);
    events.publishEvent(
        new CorrespondenceOverdue(
            assignment.getLetterId(),
            assignment.getId(),
            assignment.getCompanyId(),
            assignment.getAssigneeAccountId()));
    return true;
  }
}
