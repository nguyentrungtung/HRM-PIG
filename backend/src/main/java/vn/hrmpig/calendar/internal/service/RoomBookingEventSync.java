package vn.hrmpig.calendar.internal.service;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Component;
import vn.hrmpig.calendar.internal.entity.AttendeeTargetType;
import vn.hrmpig.calendar.internal.entity.CalendarAttendee;
import vn.hrmpig.calendar.internal.entity.CalendarAudienceType;
import vn.hrmpig.calendar.internal.entity.CalendarEvent;
import vn.hrmpig.calendar.internal.entity.CalendarEventScope;
import vn.hrmpig.calendar.internal.entity.MeetingRoom;
import vn.hrmpig.calendar.internal.entity.RecurrenceRule;
import vn.hrmpig.calendar.internal.entity.RoomBooking;
import vn.hrmpig.calendar.internal.repository.CalendarAttendeeRepository;
import vn.hrmpig.calendar.internal.repository.CalendarEventRepository;

/**
 * Keeps the attendees' calendar view of a confirmed booking: one targeted company event per booking
 * (US-40 AC1), so the TASK-069 feed and reminders apply unchanged (BR-36, default 15 minutes).
 */
@Component
class RoomBookingEventSync {

  static final int REMIND_MINUTES = 15;

  private final CalendarEventRepository events;
  private final CalendarAttendeeRepository attendees;

  RoomBookingEventSync(CalendarEventRepository events, CalendarAttendeeRepository attendees) {
    this.events = events;
    this.attendees = attendees;
  }

  /** Creates or updates the event of {@code booking}, invited employees {@code employeeIds}. */
  void sync(RoomBooking booking, MeetingRoom room, Collection<java.util.UUID> employeeIds) {
    CalendarEvent.Details details =
        new CalendarEvent.Details(
            booking.getTitle(),
            booking.getDescription(),
            room.getName(),
            booking.getStartAt(),
            booking.getEndAt(),
            false,
            RecurrenceRule.NONE,
            null,
            REMIND_MINUTES,
            CalendarAudienceType.TARGETED);
    CalendarEvent event =
        booking.getEventId() == null ? null : events.findById(booking.getEventId()).orElse(null);
    if (event == null) {
      event =
          new CalendarEvent(
              booking.getGroupId(),
              booking.getCompanyId(),
              CalendarEventScope.COMPANY,
              booking.getBookerAccountId(),
              details);
      event.linkBooking(booking.getId());
      event = events.saveAndFlush(event);
      booking.linkEvent(event.getId());
    } else {
      if (!Objects.equals(event.getStartAt(), booking.getStartAt())) {
        event.resetReminderState();
      }
      event.apply(details);
      events.saveAndFlush(event);
      attendees.deleteByEventId(event.getId());
      attendees.flush();
    }
    CalendarEvent saved = event;
    List<CalendarAttendee> rows =
        employeeIds.stream()
            .distinct()
            .map(id ->
                new CalendarAttendee(
                    saved.getGroupId(),
                    saved.getCompanyId(),
                    saved.getId(),
                    AttendeeTargetType.EMPLOYEE,
                    id))
            .toList();
    attendees.saveAllAndFlush(rows);
  }

  /** Removes the event of {@code booking}, if any. */
  void remove(RoomBooking booking) {
    if (booking.getEventId() == null) {
      return;
    }
    events.findById(booking.getEventId()).ifPresent(events::delete);
    events.flush();
    booking.linkEvent(null);
  }
}
