package vn.hrmpig.calendar.internal.service;

import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.calendar.CalendarFacade;
import vn.hrmpig.calendar.internal.repository.CalendarEventRepository;

/** Delegates {@link CalendarFacade} to internal calendar repositories/services. */
@Service
class CalendarFacadeImpl implements CalendarFacade {

  private final CalendarEventRepository events;

  CalendarFacadeImpl(CalendarEventRepository events) {
    this.events = events;
  }

  @Override
  @Transactional(readOnly = true)
  public boolean existsEvent(UUID eventId) {
    return eventId != null && events.existsById(eventId);
  }
}
