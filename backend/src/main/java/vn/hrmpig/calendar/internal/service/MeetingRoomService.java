package vn.hrmpig.calendar.internal.service;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.calendar.internal.dto.MeetingRoomRequest;
import vn.hrmpig.calendar.internal.dto.MeetingRoomResponse;
import vn.hrmpig.calendar.internal.entity.MeetingRoom;
import vn.hrmpig.calendar.internal.repository.MeetingRoomRepository;
import vn.hrmpig.calendar.internal.repository.RoomBookingRepository;
import vn.hrmpig.identity.Action;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.StaleEdits;

/** Meeting room catalogue (US-40): CALENDAR:CREATE/UPDATE/DELETE manage it, CALENDAR:VIEW reads. */
@Service
public class MeetingRoomService {

  private final MeetingRoomRepository rooms;
  private final RoomBookingRepository bookings;
  private final RoomBookingService roomBookings;
  private final CalendarGuard guard;
  private final OrganizationFacade organization;

  MeetingRoomService(
      MeetingRoomRepository rooms,
      RoomBookingRepository bookings,
      RoomBookingService roomBookings,
      CalendarGuard guard,
      OrganizationFacade organization) {
    this.rooms = rooms;
    this.bookings = bookings;
    this.roomBookings = roomBookings;
    this.guard = guard;
    this.organization = organization;
  }

  /** Rooms of {@code companyId}; inactive ones only when asked. */
  @Transactional(readOnly = true)
  public List<MeetingRoomResponse> list(UUID companyId, boolean includeInactive) {
    guard.checkCompanyView(companyId);
    List<MeetingRoom> found =
        includeInactive
            ? rooms.findByCompanyIdOrderByNameAsc(companyId)
            : rooms.findByCompanyIdAndActiveTrueOrderByNameAsc(companyId);
    return found.stream().map(MeetingRoomService::toResponse).toList();
  }

  /** Adds a room; the company lock makes the name check safe against concurrent creates. */
  @Transactional
  public MeetingRoomResponse create(UUID companyId, MeetingRoomRequest request) {
    guard.checkManageCompanyEvent(companyId, Action.CREATE);
    organization.lockCompany(companyId);
    String name = request.name().strip();
    if (rooms.existsByCompanyIdAndNameIgnoreCase(companyId, name)) {
      throw nameTaken();
    }
    MeetingRoom saved =
        rooms.saveAndFlush(new MeetingRoom(organization.groupId(), companyId, details(request)));
    return toResponse(saved);
  }

  /** Changes a room (optimistic lock). */
  @Transactional
  public MeetingRoomResponse update(UUID roomId, MeetingRoomRequest request) {
    MeetingRoom room = load(roomId);
    guard.checkManageCompanyEvent(room.getCompanyId(), Action.UPDATE);
    StaleEdits.check(request.version(), room.getVersion());
    organization.lockCompany(room.getCompanyId());
    if (rooms.existsByCompanyIdAndNameIgnoreCaseAndIdNot(
        room.getCompanyId(), request.name().strip(), roomId)) {
      throw nameTaken();
    }
    boolean wasActive = room.isActive();
    room.apply(details(request));
    MeetingRoom saved = rooms.saveAndFlush(room);
    if (wasActive && !saved.isActive()) {
      roomBookings.cancelUpcomingInRoom(roomId);
    }
    return toResponse(saved);
  }

  /**
   * Deletes an unused room; a room with bookings is deactivated to keep history and its upcoming
   * bookings are cancelled.
   */
  @Transactional
  public void delete(UUID roomId) {
    MeetingRoom room = load(roomId);
    guard.checkManageCompanyEvent(room.getCompanyId(), Action.DELETE);
    if (bookings.existsByRoomId(roomId)) {
      room.deactivate();
      rooms.saveAndFlush(room);
      roomBookings.cancelUpcomingInRoom(roomId);
    } else {
      rooms.delete(room);
      rooms.flush();
    }
  }

  /** Loads a visible room or fails with 404. */
  MeetingRoom load(UUID roomId) {
    return rooms
        .findById(roomId)
        .orElseThrow(
            () -> new BusinessException(CalendarErrorCode.ROOM_NOT_FOUND, "Room not found"));
  }

  static MeetingRoomResponse toResponse(MeetingRoom room) {
    return new MeetingRoomResponse(
        room.getId(),
        room.getCompanyId(),
        room.getName(),
        room.getCapacity(),
        room.getEquipment(),
        room.getLocation(),
        room.isRequiresApproval(),
        room.isActive(),
        room.getVersion());
  }

  private static MeetingRoom.Details details(MeetingRoomRequest request) {
    return new MeetingRoom.Details(
        request.name().strip(),
        request.capacity(),
        Texts.trimToNull(request.equipment()),
        Texts.trimToNull(request.location()),
        Boolean.TRUE.equals(request.requiresApproval()),
        Boolean.TRUE.equals(request.active()));
  }

  private static BusinessException nameTaken() {
    return new BusinessException(
        CalendarErrorCode.ROOM_NAME_TAKEN, "Another room of the company has this name");
  }
}
