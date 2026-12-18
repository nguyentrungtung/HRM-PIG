package vn.hrmpig.calendar.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;
import vn.hrmpig.calendar.internal.entity.MeetingRoom;
import vn.hrmpig.calendar.internal.entity.RoomBooking;
import vn.hrmpig.calendar.internal.entity.RoomBookingStatus;
import vn.hrmpig.calendar.internal.repository.MeetingRoomRepository;
import vn.hrmpig.calendar.internal.repository.RoomBookingRepository;
import vn.hrmpig.shared.BusinessException;

/** Unit tests for {@link RoomBookingSlotGuard} (TASK-094 TC-03, preserves TASK-090 lock order). */
class RoomBookingSlotGuardTest {

  private static final UUID GROUP = UUID.randomUUID();
  private static final UUID COMPANY = UUID.randomUUID();
  private static final Clock CLOCK =
      Clock.fixed(Instant.parse("2027-01-10T01:00:00Z"), ZoneOffset.UTC);

  private final RoomBookingRepository bookings = mock(RoomBookingRepository.class);
  private final MeetingRoomRepository rooms = mock(MeetingRoomRepository.class);
  private final RoomBookingSlotGuard guard = new RoomBookingSlotGuard(bookings, rooms, CLOCK);

  @Test
  void lockTargetRoomAlwaysLocksLowerUuidFirstInBothDirections() {
    UUID low = UUID.fromString("00000000-0000-7000-8000-000000000001");
    UUID high = UUID.fromString("00000000-0000-7000-8000-000000000002");
    MeetingRoom roomLow = activeRoom("Phòng A");
    MeetingRoom roomHigh = activeRoom("Phòng B");
    when(rooms.lockById(low)).thenReturn(Optional.of(roomLow));
    when(rooms.lockById(high)).thenReturn(Optional.of(roomHigh));

    // low -> high: locks low first, then high
    MeetingRoom firstTarget = guard.lockTargetRoom(COMPANY, low, high);
    assertThat(firstTarget).isSameAs(roomHigh);

    // high -> low: still locks low first, then high (prevents cross-room AB/BA deadlock)
    MeetingRoom secondTarget = guard.lockTargetRoom(COMPANY, high, low);
    assertThat(secondTarget).isSameAs(roomLow);

    // Single InOrder verifies all 4 invocations sequentially (calls #1-#2 and #3-#4)
    InOrder order = inOrder(rooms);
    order.verify(rooms).lockById(low);
    order.verify(rooms).lockById(high);
    order.verify(rooms).lockById(low);
    order.verify(rooms).lockById(high);
    order.verifyNoMoreInteractions();
  }

  @Test
  void flushGuardedMapsExclusionViolation23P01ToBookingConflictAndRethrowsOthers() {
    RoomBooking booking =
        new RoomBooking(
            GROUP,
            COMPANY,
            UUID.randomUUID(),
            UUID.randomUUID(),
            new RoomBooking.Details(
                UUID.randomUUID(),
                "Họp",
                null,
                Instant.parse("2027-01-10T02:00:00Z"),
                Instant.parse("2027-01-10T03:00:00Z")),
            RoomBookingStatus.CONFIRMED);

    DataIntegrityViolationException overlap =
        new DataIntegrityViolationException("exclusion", new SQLException("overlap", "23P01"));
    doThrow(overlap).when(bookings).saveAndFlush(booking);

    assertThatThrownBy(() -> guard.flushGuarded(booking))
        .isInstanceOf(BusinessException.class)
        .satisfies(e -> {
          BusinessException be = (BusinessException) e;
          assertThat(be.getErrorCode()).isEqualTo(CalendarErrorCode.BOOKING_CONFLICT);
          assertThat(be.getProperties().get("suggestions")).isEqualTo(List.of());
        });

    DataIntegrityViolationException other =
        new DataIntegrityViolationException("not null", new SQLException("null value", "23502"));
    doThrow(other).when(bookings).saveAndFlush(booking);

    assertThatThrownBy(() -> guard.flushGuarded(booking)).isSameAs(other);
  }

  @Test
  void ensureFreeThrowsConflictWithSuggestionsWhenRoomIsBusy() {
    UUID roomId = UUID.randomUUID();
    Instant start = Instant.parse("2027-01-10T02:00:00Z");
    Instant end = Instant.parse("2027-01-10T03:00:00Z");
    RoomBooking existing =
        new RoomBooking(
            GROUP,
            COMPANY,
            UUID.randomUUID(),
            UUID.randomUUID(),
            new RoomBooking.Details(roomId, "Đã đặt", null, start, end),
            RoomBookingStatus.CONFIRMED);
    ReflectionTestUtils.setField(existing, "id", UUID.randomUUID());
    when(bookings.findLiveInRoom(any(), any(), any())).thenReturn(List.of(existing));

    assertThatThrownBy(() -> guard.ensureFree(roomId, start, end, null))
        .isInstanceOf(BusinessException.class)
        .satisfies(e -> {
          BusinessException be = (BusinessException) e;
          assertThat(be.getErrorCode()).isEqualTo(CalendarErrorCode.BOOKING_CONFLICT);
          assertThat(be.getProperties()).containsKey("suggestions");
        });
  }

  private static MeetingRoom activeRoom(String name) {
    return new MeetingRoom(
        GROUP, COMPANY, new MeetingRoom.Details(name, 8, null, null, false, true));
  }
}
