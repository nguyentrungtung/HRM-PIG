package vn.hrmpig.calendar.internal.service;

import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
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
import vn.hrmpig.calendar.EventReminderDue;
import vn.hrmpig.calendar.internal.entity.CalendarAttendee;
import vn.hrmpig.calendar.internal.entity.CalendarEvent;
import vn.hrmpig.calendar.internal.repository.CalendarAttendeeRepository;
import vn.hrmpig.calendar.internal.repository.CalendarEventRepository;
import vn.hrmpig.calendar.internal.service.RecurrenceExpander.Occurrence;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.tenant.CurrentTenant;
import vn.hrmpig.shared.tenant.TenantContext;
import vn.hrmpig.shared.tenant.TenantSessions;

/**
 * Scans upcoming calendar occurrences every minute and emits {@link EventReminderDue} once per
 * occurrence using ShedLock + {@code FOR UPDATE SKIP LOCKED} (SOLUTION.md §7c, FR-54, BR-36).
 */
@Service
public class CalendarReminderScheduler {

  private static final Logger LOG = LoggerFactory.getLogger(CalendarReminderScheduler.class);
  private static final Duration MAX_LOOKAHEAD = Duration.ofDays(7);

  private final CalendarEventRepository events;
  private final CalendarAttendeeRepository attendees;
  private final CalendarAudienceResolver audience;
  private final OrganizationFacade organization;
  private final CurrentTenant tenant;
  private final ApplicationEventPublisher eventPublisher;
  private final TransactionTemplate ownTx;
  private final EntityManager entityManager;
  private final Clock clock;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  CalendarReminderScheduler(
      CalendarEventRepository events,
      CalendarAttendeeRepository attendees,
      CalendarAudienceResolver audience,
      OrganizationFacade organization,
      CurrentTenant tenant,
      ApplicationEventPublisher eventPublisher,
      PlatformTransactionManager txManager,
      EntityManager entityManager,
      Clock clock) {
    this.events = events;
    this.attendees = attendees;
    this.audience = audience;
    this.organization = organization;
    this.tenant = tenant;
    this.eventPublisher = eventPublisher;
    this.ownTx = new TransactionTemplate(txManager);
    this.ownTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    this.entityManager = entityManager;
    this.clock = clock;
  }

  /** Periodic reminder scan running every minute in Vietnam time under ShedLock. */
  @Scheduled(cron = "${app.calendar.reminder-cron:0 * * * * *}", zone = "Asia/Ho_Chi_Minh")
  @SchedulerLock(
      name = "calendar:event-reminder",
      lockAtMostFor = "PT50S",
      lockAtLeastFor = "PT10S")
  public void scheduledRun() {
    scanReminders(clock.instant());
  }

  /** Scans and dispatches due reminders as of {@code now}; returns dispatched event count. */
  public int scanReminders(Instant now) {
    TenantContext wholeGroup = TenantContext.wholeGroup(organization.groupId());
    List<UUID> candidateIds =
        tenant.callAs(
            wholeGroup,
            () ->
                ownTx.execute(s -> {
                  TenantSessions.apply(entityManager, wholeGroup);
                  return events.findReminderCandidateIds(now.plus(MAX_LOOKAHEAD));
                }));
    if (candidateIds == null || candidateIds.isEmpty()) {
      return 0;
    }
    int sent = 0;
    for (UUID id : candidateIds) {
      try {
        Boolean dispatched =
            tenant.callAs(
                wholeGroup,
                () ->
                    ownTx.execute(s -> {
                      TenantSessions.apply(entityManager, wholeGroup);
                      return remindIfDue(id, now);
                    }));
        if (Boolean.TRUE.equals(dispatched)) {
          sent++;
        }
      } catch (RuntimeException ex) {
        LOG.warn("Failed calendar reminder check for event {}", id, ex);
      }
    }
    return sent;
  }

  private boolean remindIfDue(UUID eventId, Instant now) {
    CalendarEvent event = events.findForUpdateSkipLockedById(eventId).orElse(null);
    if (event == null || event.getRemindMinutesBefore() == null) {
      return false;
    }
    Occurrence due = findNextDueOccurrence(event, now);
    if (due == null) {
      return false;
    }
    event.markReminded(due.startAt());
    events.saveAndFlush(event);
    List<CalendarAttendee> eventAttendees = attendees.findByEventId(event.getId());
    Set<UUID> recipients = audience.resolveRecipientAccountIds(event, eventAttendees);
    if (recipients.isEmpty()) {
      return false;
    }
    eventPublisher.publishEvent(
        new EventReminderDue(
            event.getId(),
            event.getGroupId(),
            event.getCompanyId(),
            event.getTitle(),
            due.startAt(),
            due.endAt(),
            event.getLocation(),
            Set.copyOf(recipients)));
    return true;
  }

  private static Occurrence findNextDueOccurrence(CalendarEvent event, Instant now) {
    int minutes = event.getRemindMinutesBefore();
    Instant windowEnd = now.plus(Duration.ofMinutes(minutes));
    List<Occurrence> occurrences =
        RecurrenceExpander.expand(
            event.getStartAt(),
            event.getEndAt(),
            event.getRecurrenceRule(),
            event.getRecurrenceUntil(),
            now,
            windowEnd);
    Instant lastReminded = event.getLastRemindedOccurrenceAt();
    for (Occurrence occ : occurrences) {
      boolean stillActive =
          occ.endAt().isAfter(now)
              || (occ.startAt().equals(occ.endAt()) && !occ.endAt().plusSeconds(60).isBefore(now));
      boolean unreminded = lastReminded == null || occ.startAt().isAfter(lastReminded);
      if (stillActive && unreminded) {
        return occ;
      }
    }
    return null;
  }
}
