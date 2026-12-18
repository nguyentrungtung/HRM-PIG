package vn.hrmpig.calendar.internal.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.hrmpig.calendar.internal.dto.AttendeeLabel;
import vn.hrmpig.calendar.internal.dto.RoomBookingResponse;
import vn.hrmpig.calendar.internal.dto.RoomScheduleResponse;
import vn.hrmpig.calendar.internal.entity.MeetingRoom;
import vn.hrmpig.calendar.internal.entity.RoomBooking;
import vn.hrmpig.calendar.internal.entity.RoomBookingAttendee;
import vn.hrmpig.calendar.internal.repository.MeetingRoomRepository;
import vn.hrmpig.calendar.internal.repository.RoomBookingAttendeeRepository;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeLabel;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.shared.BusinessException;

/** Maps room bookings to API views and resolves participant display labels (US-40, US-41). */
@Component
class RoomBookingViewMapper {

  private final RoomBookingAttendeeRepository attendees;
  private final MeetingRoomRepository rooms;
  private final EmployeeFacade employees;
  private final Clock clock;

  RoomBookingViewMapper(
      RoomBookingAttendeeRepository attendees,
      MeetingRoomRepository rooms,
      EmployeeFacade employees,
      Clock clock) {
    this.attendees = attendees;
    this.rooms = rooms;
    this.employees = employees;
    this.clock = clock;
  }

  RoomBookingResponse toResponse(
      RoomBooking booking, MeetingRoom room, List<UUID> invitees, CallerAccess caller) {
    List<UUID> ids = new ArrayList<>(invitees);
    ids.add(booking.getBookerEmployeeId());
    Map<UUID, EmployeeLabel> names = employees.employeeLabels(ids);
    List<AttendeeLabel> attendeeLabels =
        invitees.stream().map(id -> new AttendeeLabel(id, nameOf(names, id))).toList();
    boolean editable =
        booking.getBookerAccountId().equals(caller.accountId())
            && booking.getStatus().holdsSlot()
            && booking.getStartAt().isAfter(clock.instant());
    return new RoomBookingResponse(
        booking.getId(),
        booking.getCompanyId(),
        room.getId(),
        room.getName(),
        booking.getTitle(),
        booking.getDescription(),
        booking.getStartAt(),
        booking.getEndAt(),
        booking.getStatus(),
        booking.getBookerAccountId(),
        nameOf(names, booking.getBookerEmployeeId()),
        attendeeLabels,
        booking.getRequestId(),
        booking.getRejectionReason(),
        editable,
        booking.getVersion());
  }

  RoomScheduleResponse.Booking toScheduleItem(
      RoomBooking booking, Map<UUID, EmployeeLabel> names, CallerAccess caller) {
    return new RoomScheduleResponse.Booking(
        booking.getId(),
        booking.getRoomId(),
        booking.getTitle(),
        nameOf(names, booking.getBookerEmployeeId()),
        booking.getStartAt(),
        booking.getEndAt(),
        booking.getStatus(),
        booking.getBookerAccountId().equals(caller.accountId()));
  }

  List<UUID> inviteeIds(RoomBooking booking) {
    return attendees.findByBookingId(booking.getId()).stream()
        .map(RoomBookingAttendee::getEmployeeId)
        .toList();
  }

  MeetingRoom loadRoom(UUID roomId) {
    return rooms
        .findById(roomId)
        .orElseThrow(
            () -> new BusinessException(CalendarErrorCode.ROOM_NOT_FOUND, "Room not found"));
  }

  Map<UUID, EmployeeLabel> employeeLabels(Collection<UUID> ids) {
    return ids.isEmpty() ? Map.of() : employees.employeeLabels(ids);
  }

  LocalDate todayVn() {
    return LocalDate.now(clock.withZone(RecurrenceExpander.VN_ZONE));
  }

  static Set<UUID> eventEmployees(RoomBooking booking, List<UUID> invitees) {
    Set<UUID> all = new LinkedHashSet<>(invitees);
    all.add(booking.getBookerEmployeeId());
    return all;
  }

  static BusinessException notFound() {
    return new BusinessException(CalendarErrorCode.BOOKING_NOT_FOUND, "Booking not found");
  }

  private static String nameOf(Map<UUID, EmployeeLabel> names, UUID id) {
    EmployeeLabel label = names.get(id);
    return label == null ? "" : label.fullName();
  }
}
