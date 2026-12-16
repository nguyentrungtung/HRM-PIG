package vn.hrmpig.calendar;

import java.util.UUID;

/** Public API of the calendar module (.agent/rules/project/modules.md). */
public interface CalendarFacade {

  /**
   * Returns whether {@code eventId} exists inside the caller's visible companies.
   *
   * @param eventId calendar event id
   * @return true when the event is visible to the current tenant
   */
  boolean existsEvent(UUID eventId);
}
