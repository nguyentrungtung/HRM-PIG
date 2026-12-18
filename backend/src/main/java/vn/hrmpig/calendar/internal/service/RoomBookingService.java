package vn.hrmpig.calendar.internal.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.calendar.internal.dto.RoomBookingRequest;
import vn.hrmpig.calendar.internal.dto.RoomBookingResponse;
import vn.hrmpig.calendar.internal.entity.MeetingRoom;
import vn.hrmpig.calendar.internal.entity.RoomBooking;
import vn.hrmpig.calendar.internal.entity.RoomBookingAttendee;
import vn.hrmpig.calendar.internal.entity.RoomBookingStatus;
import vn.hrmpig.calendar.internal.repository.RoomBookingAttendeeRepository;
import vn.hrmpig.calendar.internal.repository.RoomBookingRepository;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeProfile;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.Feature;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;
import vn.hrmpig.shared.StaleEdits;

/**
 * Books, updates and cancels meeting rooms (US-40, US-41, UC-24, BR-33). Slot locking and overlap
 * checks live in {@link RoomBookingSlotGuard}; workflow routing lives in {@link
 * RoomBookingApprovalFlow}; read queries live in {@link RoomBookingQueryService}.
 */
@Service
public class RoomBookingService {

  private static final Duration UPCOMING_HORIZON = Duration.ofDays(400);

  private final RoomBookingRepository bookings;
  private final RoomBookingAttendeeRepository attendees;
  private final RoomBookingSlotGuard slotGuard;
  private final RoomBookingEventSync calendar;
  private final RoomBookingViewMapper views;
  private final RoomBookingApprovalFlow approvals;
  private final CalendarGuard guard;
  private final OrganizationFacade organization;
  private final EmployeeFacade employees;
  private final Clock clock;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  RoomBookingService(
      RoomBookingRepository bookings,
      RoomBookingAttendeeRepository attendees,
      RoomBookingSlotGuard slotGuard,
      RoomBookingEventSync calendar,
      RoomBookingViewMapper views,
      RoomBookingApprovalFlow approvals,
      CalendarGuard guard,
      OrganizationFacade organization,
      EmployeeFacade employees,
      Clock clock) {
    this.bookings = bookings;
    this.attendees = attendees;
    this.slotGuard = slotGuard;
    this.calendar = calendar;
    this.views = views;
    this.approvals = approvals;
    this.guard = guard;
    this.organization = organization;
    this.employees = employees;
    this.clock = clock;
  }

  /** Books a room for the caller. */
  @Transactional
  public RoomBookingResponse create(UUID companyId, RoomBookingRequest request) {
    guard.checkCompanyView(companyId);
    CallerAccess caller = guard.caller();
    EmployeeProfile booker = bookerProfile(caller, companyId);
    MeetingRoom room = slotGuard.lockBookableRoom(companyId, request.roomId());
    BookingSlotRules.validate(request.startAt(), request.endAt(), clock.instant());
    List<UUID> invitees = checkInvitees(companyId, request.attendeeEmployeeIds());
    slotGuard.ensureFree(room.getId(), request.startAt(), request.endAt(), null);
    RoomBooking booking =
        new RoomBooking(
            organization.groupId(),
            companyId,
            caller.accountId(),
            booker.id(),
            details(request),
            room.isRequiresApproval() ? RoomBookingStatus.PENDING : RoomBookingStatus.CONFIRMED);
    RoomBooking saved = slotGuard.flushGuarded(booking);
    saveInvitees(saved, invitees);
    if (room.isRequiresApproval()) {
      approvals.route(saved, room, invitees);
    } else {
      calendar.sync(saved, room, RoomBookingViewMapper.eventEmployees(saved, invitees));
    }
    return views.toResponse(bookings.saveAndFlush(saved), room, invitees, caller);
  }

  /** Changes a live booking (booker only); a moved approval-room booking is routed again. */
  @Transactional
  public RoomBookingResponse update(UUID bookingId, RoomBookingRequest request) {
    RoomBooking booking = load(bookingId);
    guard.checkCompanyView(booking.getCompanyId());
    CallerAccess caller = guard.caller();
    if (!booking.getBookerAccountId().equals(caller.accountId())) {
      throw new BusinessException(CommonErrorCode.FORBIDDEN, "Only the booker can change it");
    }
    ensureEditable(booking);
    StaleEdits.check(request.version(), booking.getVersion());
    final boolean roomChanged = !booking.getRoomId().equals(request.roomId());
    MeetingRoom room =
        slotGuard.lockTargetRoom(booking.getCompanyId(), booking.getRoomId(), request.roomId());
    final boolean timeChanged =
        !booking.getStartAt().equals(request.startAt())
            || !booking.getEndAt().equals(request.endAt());
    BookingSlotRules.validate(request.startAt(), request.endAt(), clock.instant());
    final List<UUID> invitees =
        checkInvitees(booking.getCompanyId(), request.attendeeEmployeeIds());
    slotGuard.ensureFree(room.getId(), request.startAt(), request.endAt(), booking.getId());
    booking.apply(details(request));
    slotGuard.flushGuarded(booking);
    attendees.deleteByBookingId(booking.getId());
    attendees.flush();
    saveInvitees(booking, invitees);
    approvals.applyRouting(booking, room, invitees, roomChanged || timeChanged);
    return views.toResponse(bookings.saveAndFlush(booking), room, invitees, caller);
  }

  /** Cancels a live booking (booker, or CALENDAR:DELETE) and frees its slot. */
  @Transactional
  public RoomBookingResponse cancel(UUID bookingId) {
    RoomBooking booking = load(bookingId);
    guard.checkCompanyView(booking.getCompanyId());
    CallerAccess caller = guard.caller();
    boolean booker = booking.getBookerAccountId().equals(caller.accountId());
    if (!booker && !caller.can(booking.getCompanyId(), Feature.CALENDAR, Action.DELETE)) {
      throw new BusinessException(CommonErrorCode.FORBIDDEN, "Only the booker can cancel it");
    }
    if (!booking.getStatus().holdsSlot()) {
      throw notEditable();
    }
    approvals.cancelOpenRequest(booking);
    booking.cancel();
    calendar.remove(booking);
    RoomBooking saved = bookings.saveAndFlush(booking);
    return views.toResponse(
        saved, views.loadRoom(saved.getRoomId()), views.inviteeIds(saved), caller);
  }

  /**
   * Cancels the upcoming live bookings of a room taken out of use, with their open requests and
   * calendar events, so nobody keeps a slot or a reminder for a room that is gone.
   */
  @Transactional
  public void cancelUpcomingInRoom(UUID roomId) {
    slotGuard.lockRoomIfPresent(roomId);
    Instant now = clock.instant();
    Instant horizon = now.plus(UPCOMING_HORIZON);
    for (RoomBooking booking : bookings.findLiveInRoom(roomId, now, horizon)) {
      if (booking.getStartAt().isAfter(now)) {
        approvals.cancelOpenRequest(booking);
        booking.cancel();
        calendar.remove(booking);
        bookings.saveAndFlush(booking);
      }
    }
  }

  private EmployeeProfile bookerProfile(CallerAccess caller, UUID companyId) {
    return employees
        .profileByAccount(caller.accountId())
        .filter(p -> p.companyId().equals(companyId) && p.working())
        .orElseThrow(() ->
            new BusinessException(
                CalendarErrorCode.BOOKER_NOT_EMPLOYEE,
                "Only employees of the company can book rooms"));
  }

  private RoomBooking load(UUID bookingId) {
    return bookings.findById(bookingId).orElseThrow(RoomBookingViewMapper::notFound);
  }

  private void ensureEditable(RoomBooking booking) {
    if (!booking.getStatus().holdsSlot() || !booking.getStartAt().isAfter(clock.instant())) {
      throw notEditable();
    }
  }

  private List<UUID> checkInvitees(UUID companyId, Collection<UUID> ids) {
    if (ids == null || ids.isEmpty()) {
      return List.of();
    }
    List<UUID> distinct = ids.stream().filter(Objects::nonNull).distinct().toList();
    for (UUID id : distinct) {
      boolean ok =
          employees
              .profile(id)
              .filter(p -> p.companyId().equals(companyId) && p.working())
              .isPresent();
      if (!ok) {
        throw new BusinessException(
            CalendarErrorCode.INVALID_AUDIENCE, "Invited employee is inactive or not in company");
      }
    }
    return distinct;
  }

  private void saveInvitees(RoomBooking booking, List<UUID> invitees) {
    if (invitees.isEmpty()) {
      return;
    }
    attendees.saveAllAndFlush(
        invitees.stream()
            .map(id ->
                new RoomBookingAttendee(
                    booking.getGroupId(), booking.getCompanyId(), booking.getId(), id))
            .toList());
  }

  private static RoomBooking.Details details(RoomBookingRequest request) {
    return new RoomBooking.Details(
        request.roomId(),
        request.title().strip(),
        Texts.trimToNull(request.description()),
        request.startAt(),
        request.endAt());
  }

  private static BusinessException notEditable() {
    return new BusinessException(
        CalendarErrorCode.BOOKING_NOT_EDITABLE, "The booking is closed or has already started");
  }
}
