package vn.hrmpig.calendar.internal.controller;

import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.hrmpig.calendar.internal.dto.CalendarEventDetailResponse;
import vn.hrmpig.calendar.internal.dto.CalendarEventRequest;
import vn.hrmpig.calendar.internal.dto.CalendarOccurrenceResponse;
import vn.hrmpig.calendar.internal.dto.EventSourceType;
import vn.hrmpig.calendar.internal.service.CalendarEventService;
import vn.hrmpig.calendar.internal.service.CalendarFeedService;

/** REST endpoints for company/personal calendar events and calendar feed (US-44, US-45). */
@RestController
@RequestMapping("/api/v1")
class CalendarController {

  private final CalendarEventService events;
  private final CalendarFeedService feed;

  CalendarController(CalendarEventService events, CalendarFeedService feed) {
    this.events = events;
    this.feed = feed;
  }

  @GetMapping("/companies/{companyId}/calendar/events")
  List<CalendarOccurrenceResponse> list(
      @PathVariable UUID companyId,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) Set<EventSourceType> layers) {
    return feed.list(companyId, from, to, layers);
  }

  @PostMapping("/companies/{companyId}/calendar/events")
  @ResponseStatus(HttpStatus.CREATED)
  CalendarEventDetailResponse create(
      @PathVariable UUID companyId, @Valid @RequestBody CalendarEventRequest request) {
    return events.create(companyId, request);
  }

  @GetMapping("/calendar/events/{id}")
  CalendarEventDetailResponse get(@PathVariable UUID id) {
    return events.get(id);
  }

  @PutMapping("/calendar/events/{id}")
  CalendarEventDetailResponse update(
      @PathVariable UUID id, @Valid @RequestBody CalendarEventRequest request) {
    return events.update(id, request);
  }

  @DeleteMapping("/calendar/events/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void delete(@PathVariable UUID id) {
    events.delete(id);
  }
}
