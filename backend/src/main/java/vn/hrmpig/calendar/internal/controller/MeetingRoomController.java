package vn.hrmpig.calendar.internal.controller;

import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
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
import vn.hrmpig.calendar.internal.dto.MeetingRoomRequest;
import vn.hrmpig.calendar.internal.dto.MeetingRoomResponse;
import vn.hrmpig.calendar.internal.dto.RoomBookingRequest;
import vn.hrmpig.calendar.internal.dto.RoomBookingResponse;
import vn.hrmpig.calendar.internal.dto.RoomScheduleResponse;
import vn.hrmpig.calendar.internal.service.MeetingRoomService;
import vn.hrmpig.calendar.internal.service.RoomBookingQueryService;
import vn.hrmpig.calendar.internal.service.RoomBookingService;

/** Meeting rooms and room bookings (US-40, US-41, UC-24). */
@RestController
@RequestMapping("/api/v1")
class MeetingRoomController {

  private final MeetingRoomService rooms;
  private final RoomBookingService bookings;
  private final RoomBookingQueryService queries;

  MeetingRoomController(
      MeetingRoomService rooms, RoomBookingService bookings, RoomBookingQueryService queries) {
    this.rooms = rooms;
    this.bookings = bookings;
    this.queries = queries;
  }

  @GetMapping("/companies/{companyId}/meeting-rooms")
  List<MeetingRoomResponse> listRooms(
      @PathVariable UUID companyId, @RequestParam(defaultValue = "false") boolean includeInactive) {
    return rooms.list(companyId, includeInactive);
  }

  @PostMapping("/companies/{companyId}/meeting-rooms")
  @ResponseStatus(HttpStatus.CREATED)
  MeetingRoomResponse createRoom(
      @PathVariable UUID companyId, @Valid @RequestBody MeetingRoomRequest request) {
    return rooms.create(companyId, request);
  }

  @PutMapping("/meeting-rooms/{id}")
  MeetingRoomResponse updateRoom(
      @PathVariable UUID id, @Valid @RequestBody MeetingRoomRequest request) {
    return rooms.update(id, request);
  }

  @DeleteMapping("/meeting-rooms/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void deleteRoom(@PathVariable UUID id) {
    rooms.delete(id);
  }

  @GetMapping("/companies/{companyId}/meeting-rooms/schedule")
  RoomScheduleResponse schedule(
      @PathVariable UUID companyId,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
    return queries.schedule(companyId, date);
  }

  @GetMapping("/companies/{companyId}/room-bookings/mine")
  List<RoomBookingResponse> mine(
      @PathVariable UUID companyId,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
          LocalDate from) {
    return queries.mine(companyId, from);
  }

  @PostMapping("/companies/{companyId}/room-bookings")
  @ResponseStatus(HttpStatus.CREATED)
  RoomBookingResponse book(
      @PathVariable UUID companyId, @Valid @RequestBody RoomBookingRequest request) {
    return bookings.create(companyId, request);
  }

  @GetMapping("/room-bookings/{id}")
  RoomBookingResponse getBooking(@PathVariable UUID id) {
    return queries.get(id);
  }

  @PutMapping("/room-bookings/{id}")
  RoomBookingResponse updateBooking(
      @PathVariable UUID id, @Valid @RequestBody RoomBookingRequest request) {
    return bookings.update(id, request);
  }

  @PostMapping("/room-bookings/{id}/cancel")
  RoomBookingResponse cancelBooking(@PathVariable UUID id) {
    return bookings.cancel(id);
  }
}
