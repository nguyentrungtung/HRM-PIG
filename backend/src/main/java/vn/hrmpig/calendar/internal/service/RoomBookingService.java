package vn.hrmpig.calendar.internal.service;

import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.calendar.internal.dto.AttendeeLabel;
import vn.hrmpig.calendar.internal.dto.BookingSlotSuggestion;
import vn.hrmpig.calendar.internal.dto.RoomBookingRequest;
import vn.hrmpig.calendar.internal.dto.RoomBookingResponse;
import vn.hrmpig.calendar.internal.dto.RoomScheduleResponse;
import vn.hrmpig.calendar.internal.entity.MeetingRoom;
import vn.hrmpig.calendar.internal.entity.RoomBooking;
import vn.hrmpig.calendar.internal.entity.RoomBookingAttendee;
import vn.hrmpig.calendar.internal.entity.RoomBookingStatus;
import vn.hrmpig.calendar.internal.repository.MeetingRoomRepository;
import vn.hrmpig.calendar.internal.repository.RoomBookingAttendeeRepository;
import vn.hrmpig.calendar.internal.repository.RoomBookingRepository;
import vn.hrmpig.calendar.internal.service.FreeSlotFinder.Slot;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeLabel;
import vn.hrmpig.employee.EmployeeProfile;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.Feature;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;
import vn.hrmpig.shared.StaleEdits;
import vn.hrmpig.workflow.RequestDecided;
import vn.hrmpig.workflow.WorkflowFacade;

/**
 * Books meeting rooms (US-40, US-41, UC-24, BR-33). Writes lock the room row ({@code FOR UPDATE})
 * so concurrent requests check overlaps in order without GiST exclusion deadlocks, with the
 * database exclusion constraint kept as a safety net. Rooms that need approval keep a PENDING
 * booking (slot held) routed through the {@code MEETING_ROOM_BOOKING} request type.
 */
@Service
@SuppressWarnings({"PMD.GodClass", "PMD.CyclomaticComplexity"})
public class RoomBookingService {

  static final String TEMPLATE = "MEETING_ROOM_BOOKING";
  private static final String OVERLAP_CONSTRAINT = "ex_cal_booking_room_overlap";
  private static final String EXCLUSION_VIOLATION = "23P01";
  private static final int SUGGESTIONS = 3;
  private static final Duration UPCOMING_HORIZON = Duration.ofDays(400);
  private static final DateTimeFormatter SLOT_FORMAT =
      DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(RecurrenceExpander.VN_ZONE);
  private static final DateTimeFormatter TIME_FORMAT =
      DateTimeFormatter.ofPattern("HH:mm").withZone(RecurrenceExpander.VN_ZONE);

  private final RoomBookingRepository bookings;
  private final RoomBookingAttendeeRepository attendees;
  private final MeetingRoomRepository rooms;
  private final RoomBookingEventSync calendar;
  private final CalendarGuard guard;
  private final OrganizationFacade organization;
  private final EmployeeFacade employees;
  private final WorkflowFacade workflow;
  private final Clock clock;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  RoomBookingService(
      RoomBookingRepository bookings,
      RoomBookingAttendeeRepository attendees,
      MeetingRoomRepository rooms,
      RoomBookingEventSync calendar,
      CalendarGuard guard,
      OrganizationFacade organization,
      EmployeeFacade employees,
      WorkflowFacade workflow,
      Clock clock) {
    this.bookings = bookings;
    this.attendees = attendees;
    this.rooms = rooms;
    this.calendar = calendar;
    this.guard = guard;
    this.organization = organization;
    this.employees = employees;
    this.workflow = workflow;
    this.clock = clock;
  }

  /** Books a room for the caller. */
  @Transactional
  public RoomBookingResponse create(UUID companyId, RoomBookingRequest request) {
    guard.checkCompanyView(companyId);
    CallerAccess caller = guard.caller();
    EmployeeProfile booker = bookerProfile(caller, companyId);
    MeetingRoom room = lockBookableRoom(companyId, request.roomId());
    BookingSlotRules.validate(request.startAt(), request.endAt(), clock.instant());
    List<UUID> invitees = checkInvitees(companyId, request.attendeeEmployeeIds());
    ensureFree(room.getId(), request.startAt(), request.endAt(), null);
    RoomBooking booking =
        new RoomBooking(
            organization.groupId(),
            companyId,
            caller.accountId(),
            booker.id(),
            details(request),
            room.isRequiresApproval() ? RoomBookingStatus.PENDING : RoomBookingStatus.CONFIRMED);
    RoomBooking saved = flushGuarded(booking);
    saveInvitees(saved, invitees);
    if (room.isRequiresApproval()) {
      route(saved, room, invitees);
    } else {
      calendar.sync(saved, room, eventEmployees(saved, invitees));
    }
    return toResponse(bookings.saveAndFlush(saved), room, invitees, caller);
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
        lockTargetRoom(booking.getCompanyId(), booking.getRoomId(), request.roomId());
    final boolean timeChanged =
        !booking.getStartAt().equals(request.startAt())
            || !booking.getEndAt().equals(request.endAt());
    BookingSlotRules.validate(request.startAt(), request.endAt(), clock.instant());
    final List<UUID> invitees =
        checkInvitees(booking.getCompanyId(), request.attendeeEmployeeIds());
    ensureFree(room.getId(), request.startAt(), request.endAt(), booking.getId());
    booking.apply(details(request));
    flushGuarded(booking);
    attendees.deleteByBookingId(booking.getId());
    attendees.flush();
    saveInvitees(booking, invitees);
    applyRouting(booking, room, invitees, roomChanged || timeChanged);
    return toResponse(bookings.saveAndFlush(booking), room, invitees, caller);
  }

  /** Re-routes, confirms or re-syncs a changed booking depending on its room and move. */
  private void applyRouting(
      RoomBooking booking, MeetingRoom room, List<UUID> invitees, boolean moved) {
    if (room.isRequiresApproval() && moved) {
      cancelOpenRequest(booking);
      calendar.remove(booking);
      route(booking, room, invitees);
    } else if (!room.isRequiresApproval() && booking.getStatus() == RoomBookingStatus.PENDING) {
      cancelOpenRequest(booking);
      booking.confirmWithoutApproval();
      calendar.sync(booking, room, eventEmployees(booking, invitees));
    } else if (booking.getStatus() == RoomBookingStatus.CONFIRMED) {
      calendar.sync(booking, room, eventEmployees(booking, invitees));
    }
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
    cancelOpenRequest(booking);
    booking.cancel();
    calendar.remove(booking);
    RoomBooking saved = bookings.saveAndFlush(booking);
    return toResponse(saved, loadRoom(saved.getRoomId()), inviteeIds(saved), caller);
  }

  /**
   * Cancels the upcoming live bookings of a room taken out of use, with their open requests and
   * calendar events, so nobody keeps a slot or a reminder for a room that is gone.
   */
  @Transactional
  public void cancelUpcomingInRoom(UUID roomId) {
    rooms.lockById(roomId);
    Instant now = clock.instant();
    Instant horizon = now.plus(UPCOMING_HORIZON);
    for (RoomBooking booking : bookings.findLiveInRoom(roomId, now, horizon)) {
      if (booking.getStartAt().isAfter(now)) {
        cancelOpenRequest(booking);
        booking.cancel();
        calendar.remove(booking);
        bookings.saveAndFlush(booking);
      }
    }
  }

  /** One booking, for its booker, its attendees or CALENDAR:DELETE holders. */
  @Transactional(readOnly = true)
  public RoomBookingResponse get(UUID bookingId) {
    RoomBooking booking = load(bookingId);
    guard.checkCompanyView(booking.getCompanyId());
    CallerAccess caller = guard.caller();
    List<UUID> invitees = inviteeIds(booking);
    boolean visible =
        booking.getBookerAccountId().equals(caller.accountId())
            || caller.can(booking.getCompanyId(), Feature.CALENDAR, Action.DELETE)
            || employees
                .profileByAccount(caller.accountId())
                .map(p -> invitees.contains(p.id()))
                .orElse(false);
    if (!visible) {
      throw notFound();
    }
    return toResponse(booking, loadRoom(booking.getRoomId()), invitees, caller);
  }

  /** Bookings of the caller ending after the start of {@code from} (default today). */
  @Transactional(readOnly = true)
  public List<RoomBookingResponse> mine(UUID companyId, LocalDate from) {
    guard.checkCompanyView(companyId);
    CallerAccess caller = guard.caller();
    LocalDate day = from == null ? LocalDate.now(clock.withZone(RecurrenceExpander.VN_ZONE)) : from;
    Instant start = day.atStartOfDay(RecurrenceExpander.VN_ZONE).toInstant();
    List<RoomBooking> found =
        bookings.findByCompanyIdAndBookerAccountIdAndEndAtAfterOrderByStartAtAsc(
            companyId, caller.accountId(), start);
    List<RoomBookingResponse> out = new ArrayList<>(found.size());
    for (RoomBooking b : found) {
      out.add(toResponse(b, loadRoom(b.getRoomId()), inviteeIds(b), caller));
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
    Map<UUID, EmployeeLabel> names =
        live.isEmpty()
            ? Map.of()
            : employees.employeeLabels(
                live.stream().map(RoomBooking::getBookerEmployeeId).distinct().toList());
    List<RoomScheduleResponse.Booking> items =
        live.stream()
            .map(b ->
                new RoomScheduleResponse.Booking(
                    b.getId(),
                    b.getRoomId(),
                    b.getTitle(),
                    nameOf(names, b.getBookerEmployeeId()),
                    b.getStartAt(),
                    b.getEndAt(),
                    b.getStatus(),
                    b.getBookerAccountId().equals(caller.accountId())))
            .toList();
    return new RoomScheduleResponse(
        date,
        rooms.findByCompanyIdAndActiveTrueOrderByNameAsc(companyId).stream()
            .map(MeetingRoomService::toResponse)
            .toList(),
        items);
  }

  /**
   * Applies a final workflow decision to the booking routed through it (US-41 AC1, AC3). Runs in
   * the listener transaction; ignores other request types and decisions already applied.
   */
  @Transactional
  public void handleWorkflowDecision(RequestDecided event) {
    bookings
        .findByRequestId(event.requestId())
        .ifPresent(booking -> applyDecision(booking, event.outcome()));
  }

  private void applyDecision(RoomBooking booking, RequestDecided.Outcome outcome) {
    switch (outcome) {
      case APPROVED -> {
        if (booking.getStatus() == RoomBookingStatus.PENDING) {
          booking.confirm();
          calendar.sync(
              booking, loadRoom(booking.getRoomId()), eventEmployees(booking, inviteeIds(booking)));
          bookings.saveAndFlush(booking);
        }
      }
      case REJECTED -> {
        if (booking.getStatus() == RoomBookingStatus.PENDING) {
          String reason =
              workflow
                  .requestInfo(booking.getRequestId())
                  .map(WorkflowFacade.SystemRequestInfo::rejectionReason)
                  .orElse(null);
          booking.reject(reason);
          bookings.saveAndFlush(booking);
        }
      }
      case CANCELLED, REVOKED -> {
        if (booking.getStatus().holdsSlot()) {
          booking.cancel();
          calendar.remove(booking);
          bookings.saveAndFlush(booking);
        }
      }
      default -> {
        // STEP_APPROVED: the request goes on; the slot stays held.
      }
    }
  }

  private void route(RoomBooking booking, MeetingRoom room, List<UUID> invitees) {
    WorkflowFacade.SubmittedRequest submitted =
        workflow.submitSystemRequest(
            booking.getCompanyId(),
            booking.getBookerAccountId(),
            TEMPLATE,
            Map.of(
                "room", room.getName(),
                "title", booking.getTitle(),
                "slot",
                    SLOT_FORMAT.format(booking.getStartAt())
                        + " – "
                        + TIME_FORMAT.format(booking.getEndAt())));
    booking.awaitApproval(submitted.requestId());
    if (submitted.approvedImmediately()) {
      booking.confirm();
      calendar.sync(booking, room, eventEmployees(booking, invitees));
    }
  }

  private void cancelOpenRequest(RoomBooking booking) {
    if (booking.getStatus() == RoomBookingStatus.PENDING && booking.getRequestId() != null) {
      workflow.cancelSystemRequest(booking.getRequestId(), booking.getBookerAccountId());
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

  private MeetingRoom lockTargetRoom(UUID companyId, UUID currentRoomId, UUID targetRoomId) {
    if (currentRoomId.equals(targetRoomId)) {
      return lockRoom(currentRoomId);
    }
    if (currentRoomId.compareTo(targetRoomId) < 0) {
      lockRoom(currentRoomId);
      return lockBookableRoom(companyId, targetRoomId);
    }
    MeetingRoom target = lockBookableRoom(companyId, targetRoomId);
    lockRoom(currentRoomId);
    return target;
  }

  private MeetingRoom lockBookableRoom(UUID companyId, UUID roomId) {
    MeetingRoom room = lockRoom(roomId);
    if (!room.getCompanyId().equals(companyId)) {
      throw new BusinessException(CalendarErrorCode.ROOM_NOT_FOUND, "Room not found");
    }
    if (!room.isActive()) {
      throw new BusinessException(CalendarErrorCode.ROOM_INACTIVE, "Room is not in use");
    }
    return room;
  }

  private MeetingRoom lockRoom(UUID roomId) {
    return rooms
        .lockById(roomId)
        .orElseThrow(
            () -> new BusinessException(CalendarErrorCode.ROOM_NOT_FOUND, "Room not found"));
  }

  private MeetingRoom loadRoom(UUID roomId) {
    return rooms
        .findById(roomId)
        .orElseThrow(
            () -> new BusinessException(CalendarErrorCode.ROOM_NOT_FOUND, "Room not found"));
  }

  private RoomBooking load(UUID bookingId) {
    return bookings.findById(bookingId).orElseThrow(RoomBookingService::notFound);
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

  private void ensureFree(UUID roomId, Instant start, Instant end, UUID self) {
    boolean taken =
        bookings.findLiveInRoom(roomId, start, end).stream().anyMatch(b -> !b.getId().equals(self));
    if (!taken) {
      return;
    }
    LocalDate day = start.atZone(RecurrenceExpander.VN_ZONE).toLocalDate();
    List<Slot> busy =
        bookings
            .findLiveInRoom(
                roomId,
                day.atStartOfDay(RecurrenceExpander.VN_ZONE).toInstant(),
                day.plusDays(1).atStartOfDay(RecurrenceExpander.VN_ZONE).toInstant())
            .stream()
            .filter(b -> !b.getId().equals(self))
            .map(b -> new Slot(b.getStartAt(), b.getEndAt()))
            .toList();
    List<BookingSlotSuggestion> suggestions =
        FreeSlotFinder.suggest(start, end, busy, clock.instant(), SUGGESTIONS).stream()
            .map(s -> new BookingSlotSuggestion(s.startAt(), s.endAt()))
            .toList();
    throw conflict(suggestions);
  }

  private RoomBooking flushGuarded(RoomBooking booking) {
    try {
      return bookings.saveAndFlush(booking);
    } catch (DataIntegrityViolationException e) {
      if (isOverlap(e)) {
        throw conflict(List.of());
      }
      throw e;
    }
  }

  private static boolean isOverlap(Throwable e) {
    for (Throwable t = e; t != null; t = t.getCause()) {
      if (t instanceof SQLException sql && EXCLUSION_VIOLATION.equals(sql.getSQLState())) {
        return true;
      }
      if (t.getMessage() != null && t.getMessage().contains(OVERLAP_CONSTRAINT)) {
        return true;
      }
    }
    return false;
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

  private List<UUID> inviteeIds(RoomBooking booking) {
    return attendees.findByBookingId(booking.getId()).stream()
        .map(RoomBookingAttendee::getEmployeeId)
        .toList();
  }

  private static Set<UUID> eventEmployees(RoomBooking booking, List<UUID> invitees) {
    Set<UUID> all = new LinkedHashSet<>(invitees);
    all.add(booking.getBookerEmployeeId());
    return all;
  }

  private RoomBookingResponse toResponse(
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

  private static String nameOf(Map<UUID, EmployeeLabel> names, UUID id) {
    EmployeeLabel label = names.get(id);
    return label == null ? "" : label.fullName();
  }

  private static RoomBooking.Details details(RoomBookingRequest request) {
    return new RoomBooking.Details(
        request.roomId(),
        request.title().strip(),
        Texts.trimToNull(request.description()),
        request.startAt(),
        request.endAt());
  }

  private static BusinessException conflict(List<BookingSlotSuggestion> suggestions) {
    return new BusinessException(
        CalendarErrorCode.BOOKING_CONFLICT,
        "The room is already booked at that time",
        Map.of("suggestions", suggestions));
  }

  private static BusinessException notEditable() {
    return new BusinessException(
        CalendarErrorCode.BOOKING_NOT_EDITABLE, "The booking is closed or has already started");
  }

  private static BusinessException notFound() {
    return new BusinessException(CalendarErrorCode.BOOKING_NOT_FOUND, "Booking not found");
  }
}
