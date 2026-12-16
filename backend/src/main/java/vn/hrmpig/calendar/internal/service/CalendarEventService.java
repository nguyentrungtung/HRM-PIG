package vn.hrmpig.calendar.internal.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.calendar.internal.dto.CalendarEventDetailResponse;
import vn.hrmpig.calendar.internal.dto.CalendarEventRequest;
import vn.hrmpig.calendar.internal.entity.AttendeeTargetType;
import vn.hrmpig.calendar.internal.entity.CalendarAttendee;
import vn.hrmpig.calendar.internal.entity.CalendarEvent;
import vn.hrmpig.calendar.internal.entity.CalendarEventScope;
import vn.hrmpig.calendar.internal.entity.RecurrenceRule;
import vn.hrmpig.calendar.internal.repository.CalendarAttendeeRepository;
import vn.hrmpig.calendar.internal.repository.CalendarEventRepository;
import vn.hrmpig.calendar.internal.service.CalendarAudienceResolver.Labels;
import vn.hrmpig.calendar.internal.service.CalendarAudienceValidator.ResolvedAudience;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeProfile;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;
import vn.hrmpig.shared.StaleEdits;

/** Creates, reads, updates, and deletes company and personal calendar events (US-44, US-45). */
@Service
public class CalendarEventService {

  private final CalendarEventRepository events;
  private final CalendarAttendeeRepository attendees;
  private final CalendarAudienceValidator validator;
  private final CalendarAudienceResolver audience;
  private final CalendarGuard guard;
  private final OrganizationFacade organization;
  private final EmployeeFacade employees;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  CalendarEventService(
      CalendarEventRepository events,
      CalendarAttendeeRepository attendees,
      CalendarAudienceValidator validator,
      CalendarAudienceResolver audience,
      CalendarGuard guard,
      OrganizationFacade organization,
      EmployeeFacade employees) {
    this.events = events;
    this.attendees = attendees;
    this.validator = validator;
    this.audience = audience;
    this.guard = guard;
    this.organization = organization;
    this.employees = employees;
  }

  /** Creates a new company or personal calendar event inside {@code companyId}. */
  @Transactional
  public CalendarEventDetailResponse create(UUID companyId, CalendarEventRequest request) {
    CallerAccess caller = authorizeWrite(companyId, request.scope(), Action.CREATE);
    validator.validateSchedule(request);
    ResolvedAudience resolved = validator.validateAudience(companyId, request);
    UUID groupId = organization.groupId();
    CalendarEvent saved =
        events.saveAndFlush(
            new CalendarEvent(
                groupId,
                companyId,
                request.scope(),
                caller.accountId(),
                toDetails(request, resolved)));
    List<CalendarAttendee> savedAttendees = saveAttendees(saved, resolved);
    return toDetailResponse(saved, savedAttendees, true);
  }

  /** Returns detailed metadata and invitees of a visible calendar event. */
  @Transactional(readOnly = true)
  public CalendarEventDetailResponse get(UUID eventId) {
    CallerAccess caller = guard.caller();
    CalendarEvent event = loadEvent(eventId);
    guard.checkCompanyView(event.getCompanyId());
    List<CalendarAttendee> eventAttendees = attendees.findByEventId(event.getId());
    boolean canManage = guard.canManageCompanyEvents(caller, event.getCompanyId());
    Optional<EmployeeProfile> callerProfile = employees.profileByAccount(caller.accountId());
    if (!audience.canViewEvent(event, eventAttendees, caller, canManage, callerProfile)) {
      throw new BusinessException(CommonErrorCode.NOT_FOUND, "Event not found");
    }
    return toDetailResponse(event, eventAttendees, canEdit(event, caller));
  }

  /** Updates an existing company or personal calendar event with optimistic lock checking. */
  @Transactional
  public CalendarEventDetailResponse update(UUID eventId, CalendarEventRequest request) {
    CalendarEvent event = loadEvent(eventId);
    CallerAccess caller = authorizeWrite(event.getCompanyId(), event.getScope(), Action.UPDATE);
    ensureNotBookingEvent(event);
    ensureOwnerIfPersonal(event, caller);
    if (request.scope() != event.getScope()) {
      throw new BusinessException(
          CommonErrorCode.VALIDATION_FAILED, "Event scope cannot be changed");
    }
    StaleEdits.check(request.version(), event.getVersion());
    validator.validateSchedule(request);
    ResolvedAudience resolved = validator.validateAudience(event.getCompanyId(), request);
    if (scheduleChanged(event, request)) {
      event.resetReminderState();
    }
    event.apply(toDetails(request, resolved));
    CalendarEvent saved = events.saveAndFlush(event);
    attendees.deleteByEventId(saved.getId());
    attendees.flush();
    List<CalendarAttendee> savedAttendees = saveAttendees(saved, resolved);
    return toDetailResponse(saved, savedAttendees, true);
  }

  /** Deletes a company or personal calendar event. */
  @Transactional
  public void delete(UUID eventId) {
    CalendarEvent event = loadEvent(eventId);
    CallerAccess caller = authorizeWrite(event.getCompanyId(), event.getScope(), Action.DELETE);
    ensureNotBookingEvent(event);
    ensureOwnerIfPersonal(event, caller);
    events.delete(event);
    events.flush();
  }

  private CallerAccess authorizeWrite(UUID companyId, CalendarEventScope scope, Action action) {
    if (scope == CalendarEventScope.COMPANY) {
      guard.checkManageCompanyEvent(companyId, action);
    } else {
      guard.checkCompanyView(companyId);
    }
    return guard.caller();
  }

  private static void ensureOwnerIfPersonal(CalendarEvent event, CallerAccess caller) {
    if (event.getScope() == CalendarEventScope.PERSONAL
        && !event.getOwnerAccountId().equals(caller.accountId())) {
      throw new BusinessException(CommonErrorCode.NOT_FOUND, "Event not found");
    }
  }

  private static void ensureNotBookingEvent(CalendarEvent event) {
    if (event.getBookingId() != null) {
      throw new BusinessException(
          CalendarErrorCode.EVENT_MANAGED_BY_BOOKING, "Change the room booking instead");
    }
  }

  private static boolean canEdit(CalendarEvent event, CallerAccess caller) {
    if (event.getBookingId() != null) {
      return false;
    }
    if (event.getScope() == CalendarEventScope.PERSONAL) {
      return event.getOwnerAccountId().equals(caller.accountId());
    }
    return caller.can(event.getCompanyId(), vn.hrmpig.identity.Feature.CALENDAR, Action.UPDATE)
        || caller.can(event.getCompanyId(), vn.hrmpig.identity.Feature.CALENDAR, Action.DELETE);
  }

  private CalendarEvent loadEvent(UUID eventId) {
    return events
        .findById(eventId)
        .orElseThrow(() -> new BusinessException(CommonErrorCode.NOT_FOUND, "Event not found"));
  }

  private static boolean scheduleChanged(CalendarEvent event, CalendarEventRequest request) {
    RecurrenceRule nextRule =
        request.recurrenceRule() == null ? RecurrenceRule.NONE : request.recurrenceRule();
    return !event.getStartAt().equals(request.startAt())
        || !event.getEndAt().equals(request.endAt())
        || event.getRecurrenceRule() != nextRule
        || !Objects.equals(event.getRecurrenceUntil(), request.recurrenceUntil())
        || !Objects.equals(event.getRemindMinutesBefore(), request.remindMinutesBefore());
  }

  private List<CalendarAttendee> saveAttendees(CalendarEvent event, ResolvedAudience resolved) {
    if (resolved.unitIds().isEmpty() && resolved.employeeIds().isEmpty()) {
      return List.of();
    }
    List<CalendarAttendee> rows =
        new ArrayList<>(resolved.unitIds().size() + resolved.employeeIds().size());
    for (UUID unitId : resolved.unitIds()) {
      rows.add(
          new CalendarAttendee(
              event.getGroupId(),
              event.getCompanyId(),
              event.getId(),
              AttendeeTargetType.UNIT,
              unitId));
    }
    for (UUID empId : resolved.employeeIds()) {
      rows.add(
          new CalendarAttendee(
              event.getGroupId(),
              event.getCompanyId(),
              event.getId(),
              AttendeeTargetType.EMPLOYEE,
              empId));
    }
    return attendees.saveAllAndFlush(rows);
  }

  private CalendarEventDetailResponse toDetailResponse(
      CalendarEvent event, List<CalendarAttendee> rows, boolean editable) {
    Labels labels = audience.loadLabels(rows);
    return new CalendarEventDetailResponse(
        event.getId(),
        event.getCompanyId(),
        event.getScope(),
        event.getOwnerAccountId(),
        event.getTitle(),
        event.getDescription(),
        event.getLocation(),
        event.getStartAt(),
        event.getEndAt(),
        event.isAllDay(),
        event.getRecurrenceRule(),
        event.getRecurrenceUntil(),
        event.getRemindMinutesBefore(),
        event.getAudienceType(),
        labels.units(),
        labels.employees(),
        editable,
        event.getVersion());
  }

  private static CalendarEvent.Details toDetails(
      CalendarEventRequest request, ResolvedAudience resolved) {
    RecurrenceRule rule =
        request.recurrenceRule() == null ? RecurrenceRule.NONE : request.recurrenceRule();
    return new CalendarEvent.Details(
        request.title().strip(),
        trimToNull(request.description()),
        trimToNull(request.location()),
        request.startAt(),
        request.endAt(),
        Boolean.TRUE.equals(request.allDay()),
        rule,
        request.recurrenceUntil(),
        request.remindMinutesBefore(),
        resolved.audienceType());
  }

  private static String trimToNull(String value) {
    if (value == null) {
      return null;
    }
    String stripped = value.strip();
    return stripped.isEmpty() ? null : stripped;
  }
}
