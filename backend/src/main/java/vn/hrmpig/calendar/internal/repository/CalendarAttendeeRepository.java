package vn.hrmpig.calendar.internal.repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.hrmpig.calendar.internal.entity.CalendarAttendee;

/** Explicit attendees of targeted company calendar events. */
public interface CalendarAttendeeRepository extends JpaRepository<CalendarAttendee, UUID> {

  /** Attendees of one event. */
  List<CalendarAttendee> findByEventId(UUID eventId);

  /** Attendees of many events in one batch (prevents N+1). */
  List<CalendarAttendee> findByEventIdIn(Collection<UUID> eventIds);

  /** Deletes all attendees of one event before replacing them. */
  void deleteByEventId(UUID eventId);
}
