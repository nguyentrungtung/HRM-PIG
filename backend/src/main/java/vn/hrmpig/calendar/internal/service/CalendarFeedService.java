package vn.hrmpig.calendar.internal.service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.calendar.internal.dto.CalendarOccurrenceResponse;
import vn.hrmpig.calendar.internal.dto.EventSourceType;
import vn.hrmpig.calendar.internal.entity.CalendarAttendee;
import vn.hrmpig.calendar.internal.entity.CalendarAudienceType;
import vn.hrmpig.calendar.internal.entity.CalendarEvent;
import vn.hrmpig.calendar.internal.entity.CalendarEventScope;
import vn.hrmpig.calendar.internal.repository.CalendarAttendeeRepository;
import vn.hrmpig.calendar.internal.repository.CalendarEventRepository;
import vn.hrmpig.calendar.internal.service.RecurrenceExpander.Occurrence;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeProfile;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.Feature;
import vn.hrmpig.shared.BusinessException;

/**
 * Aggregates visible company events, personal events, and BR-36 auto-events across a bounded date
 * window {@code [from, to]} (US-44, US-45).
 */
@Service
public class CalendarFeedService {

  private static final int MAX_RANGE_DAYS = 93;

  private final CalendarEventRepository events;
  private final CalendarAttendeeRepository attendees;
  private final CalendarAudienceResolver audience;
  private final CalendarAutoEventProvider autoEvents;
  private final CalendarGuard guard;
  private final EmployeeFacade employees;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  CalendarFeedService(
      CalendarEventRepository events,
      CalendarAttendeeRepository attendees,
      CalendarAudienceResolver audience,
      CalendarAutoEventProvider autoEvents,
      CalendarGuard guard,
      EmployeeFacade employees) {
    this.events = events;
    this.attendees = attendees;
    this.audience = audience;
    this.autoEvents = autoEvents;
    this.guard = guard;
    this.employees = employees;
  }

  /** Lists calendar occurrences in {@code [from, to]} filtered by requested {@code layers}. */
  @Transactional(readOnly = true)
  public List<CalendarOccurrenceResponse> list(
      UUID companyId, LocalDate from, LocalDate to, Set<EventSourceType> layers) {
    guard.checkCompanyView(companyId);
    validateDateRange(from, to);
    CallerAccess caller = guard.caller();
    Set<EventSourceType> activeLayers =
        (layers == null || layers.isEmpty()) ? EnumSet.allOf(EventSourceType.class) : layers;
    Instant windowStart = from.atStartOfDay(RecurrenceExpander.VN_ZONE).toInstant();
    Instant windowEnd =
        to.plusDays(1).atStartOfDay(RecurrenceExpander.VN_ZONE).toInstant().minusNanos(1);

    List<CalendarOccurrenceResponse> results = new ArrayList<>();
    if (activeLayers.contains(EventSourceType.COMPANY_EVENT)
        || activeLayers.contains(EventSourceType.PERSONAL_EVENT)
        || activeLayers.contains(EventSourceType.MEETING)) {
      appendPersistedEvents(results, companyId, caller, activeLayers, windowStart, windowEnd);
    }
    autoEvents.append(results, companyId, caller, from, to, activeLayers);
    results.sort(
        Comparator.comparing(CalendarOccurrenceResponse::startAt)
            .thenComparing(CalendarOccurrenceResponse::title));
    return List.copyOf(results);
  }

  private void appendPersistedEvents(
      List<CalendarOccurrenceResponse> out,
      UUID companyId,
      CallerAccess caller,
      Set<EventSourceType> layers,
      Instant windowStart,
      Instant windowEnd) {
    List<CalendarEvent> candidates =
        events.findCandidatesInRange(companyId, caller.accountId(), windowStart, windowEnd);
    if (candidates.isEmpty()) {
      return;
    }
    Map<UUID, List<CalendarAttendee>> attendeesByEvent = loadTargetedAttendees(candidates);
    boolean canManageCompany = guard.canManageCompanyEvents(caller, companyId);
    boolean canEditCompany =
        caller.can(companyId, Feature.CALENDAR, Action.UPDATE)
            || caller.can(companyId, Feature.CALENDAR, Action.DELETE);
    Optional<EmployeeProfile> callerProfile = employees.profileByAccount(caller.accountId());
    Map<UUID, Set<UUID>> subtreeCache = new HashMap<>();

    for (CalendarEvent event : candidates) {
      EventSourceType source = sourceOf(event);
      if (!layers.contains(source)) {
        continue;
      }
      if (!isVisibleInFeed(
          event, attendeesByEvent, caller, canManageCompany, callerProfile, subtreeCache)) {
        continue;
      }
      boolean editable =
          event.getBookingId() == null
              && (event.getScope() == CalendarEventScope.PERSONAL
                  ? event.getOwnerAccountId().equals(caller.accountId())
                  : canEditCompany);
      for (Occurrence occ :
          RecurrenceExpander.expand(
              event.getStartAt(),
              event.getEndAt(),
              event.getRecurrenceRule(),
              event.getRecurrenceUntil(),
              windowStart,
              windowEnd)) {
        out.add(toOccurrenceResponse(event, source, occ, editable));
      }
    }
  }

  private static EventSourceType sourceOf(CalendarEvent event) {
    if (event.getBookingId() != null) {
      return EventSourceType.MEETING;
    }
    return event.getScope() == CalendarEventScope.COMPANY
        ? EventSourceType.COMPANY_EVENT
        : EventSourceType.PERSONAL_EVENT;
  }

  private boolean isVisibleInFeed(
      CalendarEvent event,
      Map<UUID, List<CalendarAttendee>> attendeesByEvent,
      CallerAccess caller,
      boolean canManageCompany,
      Optional<EmployeeProfile> callerProfile,
      Map<UUID, Set<UUID>> subtreeCache) {
    if (event.getScope() == CalendarEventScope.PERSONAL) {
      return event.getOwnerAccountId().equals(caller.accountId());
    }
    if (canManageCompany || event.getAudienceType() == CalendarAudienceType.COMPANY) {
      return true;
    }
    return callerProfile
        .filter(p -> p.companyId().equals(event.getCompanyId()))
        .map(p ->
            audience.matchesAttendee(
                p, attendeesByEvent.getOrDefault(event.getId(), List.of()), subtreeCache))
        .orElse(false);
  }

  private Map<UUID, List<CalendarAttendee>> loadTargetedAttendees(List<CalendarEvent> candidates) {
    List<UUID> targetedIds =
        candidates.stream()
            .filter(e -> e.getAudienceType() == CalendarAudienceType.TARGETED)
            .map(CalendarEvent::getId)
            .toList();
    if (targetedIds.isEmpty()) {
      return Map.of();
    }
    return attendees.findByEventIdIn(targetedIds).stream()
        .collect(Collectors.groupingBy(CalendarAttendee::getEventId));
  }

  private static CalendarOccurrenceResponse toOccurrenceResponse(
      CalendarEvent event, EventSourceType source, Occurrence occ, boolean editable) {
    return new CalendarOccurrenceResponse(
        event.getId() + ":" + occ.startAt().toEpochMilli(),
        event.getId(),
        event.getBookingId() == null ? event.getId() : event.getBookingId(),
        source,
        event.getTitle(),
        event.getDescription(),
        event.getLocation(),
        occ.startAt(),
        occ.endAt(),
        event.isAllDay(),
        event.getRecurrenceRule(),
        event.getRemindMinutesBefore(),
        editable);
  }

  private static void validateDateRange(LocalDate from, LocalDate to) {
    if (from == null || to == null || to.isBefore(from)) {
      throw new BusinessException(
          CalendarErrorCode.INVALID_TIME_RANGE, "to must be on or after from");
    }
    if (ChronoUnit.DAYS.between(from, to) + 1 > MAX_RANGE_DAYS) {
      throw new BusinessException(
          CalendarErrorCode.INVALID_TIME_RANGE,
          "Calendar range must not exceed " + MAX_RANGE_DAYS + " days");
    }
  }
}
