package vn.hrmpig.workflow.internal.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.tenant.CurrentTenant;
import vn.hrmpig.shared.tenant.TenantContext;
import vn.hrmpig.workflow.RequestStepOverdue;
import vn.hrmpig.workflow.internal.entity.Request;
import vn.hrmpig.workflow.internal.entity.RequestApprover;
import vn.hrmpig.workflow.internal.entity.RequestStep;
import vn.hrmpig.workflow.internal.entity.StepState;
import vn.hrmpig.workflow.internal.repository.RequestRepository;

/**
 * Periodically scans pending approval steps and emits {@link RequestStepOverdue} once per step that
 * waited past its company's reminder hours (US-16, BR-19).
 */
@Service
public class ApprovalReminderScheduler {

  private static final Logger LOG = LoggerFactory.getLogger(ApprovalReminderScheduler.class);
  private static final int DEFAULT_HOURS = 24;

  private final RequestRepository requests;
  private final OrganizationFacade organization;
  private final CurrentTenant tenant;
  private final ApplicationEventPublisher events;
  private final TransactionTemplate ownTx;
  private final Clock clock;

  ApprovalReminderScheduler(
      RequestRepository requests,
      OrganizationFacade organization,
      CurrentTenant tenant,
      ApplicationEventPublisher events,
      PlatformTransactionManager txManager,
      Clock clock) {
    this.requests = requests;
    this.organization = organization;
    this.tenant = tenant;
    this.events = events;
    this.ownTx = new TransactionTemplate(txManager);
    this.ownTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    this.clock = clock;
  }

  /** Periodic reminder scan (every 15 minutes in Vietnam time) under ShedLock. */
  @Scheduled(cron = "${app.workflow.reminder-cron:0 */15 * * * *}", zone = "Asia/Ho_Chi_Minh")
  @SchedulerLock(
      name = "workflow:approval-reminder",
      lockAtMostFor = "PT10M",
      lockAtLeastFor = "PT10S")
  public void scheduledRun() {
    scanDueReminders();
  }

  /** Scans pending approval steps past their company's reminder hours (callable without lock). */
  public void scanDueReminders() {
    TenantContext wholeGroup = TenantContext.wholeGroup(organization.groupId());
    Map<UUID, Integer> hoursByCompany =
        tenant.callAs(
            wholeGroup, () -> ownTx.execute(s -> organization.approvalReminderHoursByCompany()));
    int minHours =
        hoursByCompany == null || hoursByCompany.isEmpty()
            ? DEFAULT_HOURS
            : hoursByCompany.values().stream().min(Integer::compareTo).orElse(DEFAULT_HOURS);
    Instant minCutoff = clock.instant().minus(Duration.ofHours(minHours));
    List<UUID> candidateIds =
        tenant.callAs(
            wholeGroup,
            () -> ownTx.execute(s -> requests.findOpenStepIdsPendingReminder(minCutoff)));
    if (candidateIds == null || candidateIds.isEmpty()) {
      return;
    }
    for (UUID id : candidateIds) {
      try {
        tenant.callAs(wholeGroup, () -> ownTx.execute(s -> remindIfOverdue(id, hoursByCompany)));
      } catch (RuntimeException ex) {
        LOG.warn("Failed approval reminder check for request {}", id, ex);
      }
    }
  }

  private boolean remindIfOverdue(UUID requestId, Map<UUID, Integer> hoursByCompany) {
    Request request = requests.findForUpdateSkipLockedById(requestId).orElse(null);
    if (request == null || !request.getStatus().open() || request.getCurrentStep() == null) {
      return false;
    }
    int pos = request.getCurrentStep();
    RequestStep step = request.getSteps().get(pos - 1);
    if (step.getState() != StepState.PENDING
        || step.getRemindedAt() != null
        || step.getOpenedAt() == null) {
      return false;
    }
    int limitHours = hoursByCompany.getOrDefault(request.getCompanyId(), DEFAULT_HOURS);
    Instant now = clock.instant();
    Instant cutoff = now.minus(Duration.ofHours(limitHours));
    if (step.getOpenedAt().isAfter(cutoff)) {
      return false;
    }
    Set<UUID> approvers =
        request.getApprovers().stream()
            .filter(a -> a.getPosition() == pos)
            .map(RequestApprover::getAccountId)
            .collect(Collectors.toCollection(LinkedHashSet::new));
    if (approvers.isEmpty()) {
      return false;
    }
    step.markReminded(now);
    requests.saveAndFlush(request);
    long hoursWaiting = Duration.between(step.getOpenedAt(), now).toHours();
    events.publishEvent(
        new RequestStepOverdue(
            request.getId(), request.getCompanyId(), pos, Set.copyOf(approvers), hoursWaiting));
    return true;
  }
}
