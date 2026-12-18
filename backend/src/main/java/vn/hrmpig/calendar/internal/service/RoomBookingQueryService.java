package vn.hrmpig.calendar.internal.service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.calendar.internal.dto.RoomBookingResponse;
import vn.hrmpig.calendar.internal.dto.RoomScheduleResponse;
import vn.hrmpig.calendar.internal.entity.RoomBooking;
import vn.hrmpig.calendar.internal.repository.MeetingRoomRepository;
import vn.hrmpig.calendar.internal.repository.RoomBookingRepository;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeLabel;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.Feature;
import vn.hrmpig.shared.BusinessException;

/** Read-only room booking queries and daily room schedule grid (US-40, US-41, UC-24). */
@Service
public class RoomBookingQueryService {

  private final RoomBookingRepository bookings;
  private final MeetingRoomRepository rooms;
  private final RoomBookingViewMapper views;
  private final CalendarGuard guard;
  private final EmployeeFacade employees;

  RoomBookingQueryService(
      RoomBookingRepository bookings,
      MeetingRoomRepository rooms,
      RoomBookingViewMapper views,
      CalendarGuard guard,
      EmployeeFacade employees) {
    this.bookings = bookings;
    this.rooms = rooms;
    this.views = views;
    this.guard = guard;
    this.employees = employees;
  }

  /** One booking, for its booker, its attendees or CALENDAR:DELETE holders. */
  @Transactional(readOnly = true)
  public RoomBookingResponse get(UUID bookingId) {
    RoomBooking booking = bookings.findById(bookingId).orElseThrow(RoomBookingViewMapper::notFound);
    guard.checkCompanyView(booking.getCompanyId());
    CallerAccess caller = guard.caller();
    List<UUID> invitees = views.inviteeIds(booking);
    boolean visible =
        booking.getBookerAccountId().equals(caller.accountId())
            || caller.can(booking.getCompanyId(), Feature.CALENDAR, Action.DELETE)
            || employees
                .profileByAccount(caller.accountId())
                .map(p -> invitees.contains(p.id()))
                .orElse(false);
    if (!visible) {
      throw RoomBookingViewMapper.notFound();
    }
    return views.toResponse(booking, views.loadRoom(booking.getRoomId()), invitees, caller);
  }

  /** Bookings of the caller ending after the start of {@code from} (default today). */
  @Transactional(readOnly = true)
  public List<RoomBookingResponse> mine(UUID companyId, LocalDate from) {
    guard.checkCompanyView(companyId);
    CallerAccess caller = guard.caller();
    LocalDate day = from == null ? views.todayVn() : from;
    Instant start = day.atStartOfDay(RecurrenceExpander.VN_ZONE).toInstant();
    List<RoomBooking> found =
        bookings.findByCompanyIdAndBookerAccountIdAndEndAtAfterOrderByStartAtAsc(
            companyId, caller.accountId(), start);
    List<RoomBookingResponse> out = new ArrayList<>(found.size());
    for (RoomBooking b : found) {
      out.add(views.toResponse(b, views.loadRoom(b.getRoomId()), views.inviteeIds(b), caller));
    }
    return out;
  }

  /** Active rooms and live bookings on {@code date} for the grid. */
  @Transactional(readOnly = true)
  public RoomScheduleResponse schedule(UUID companyId, LocalDate date) {
    guard.checkCompanyView(companyId);
    if (date == null) {
      throw new BusinessException(CalendarErrorCode.INVALID_TIME_RANGE, "date is required");
    }
    CallerAccess caller = guard.caller();
    Instant from = date.atStartOfDay(RecurrenceExpander.VN_ZONE).toInstant();
    Instant to = date.plusDays(1).atStartOfDay(RecurrenceExpander.VN_ZONE).toInstant();
    List<RoomBooking> live = bookings.findLiveInCompany(companyId, from, to);
    List<UUID> bookerIds = live.stream().map(RoomBooking::getBookerEmployeeId).distinct().toList();
    Map<UUID, EmployeeLabel> names = views.employeeLabels(bookerIds);
    List<RoomScheduleResponse.Booking> items =
        live.stream().map(b -> views.toScheduleItem(b, names, caller)).toList();
    return new RoomScheduleResponse(
        date,
        rooms.findByCompanyIdAndActiveTrueOrderByNameAsc(companyId).stream()
            .map(MeetingRoomService::toResponse)
            .toList(),
        items);
  }
}
