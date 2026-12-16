package vn.hrmpig.calendar.internal.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.hrmpig.calendar.internal.entity.RoomBooking;

/** Room bookings; Hibernate filters and RLS restrict them to visible companies. */
public interface RoomBookingRepository extends JpaRepository<RoomBooking, UUID> {

  /** Live (PENDING, CONFIRMED) bookings of a company overlapping {@code [from, to)}. */
  @Query(
      "select b from RoomBooking b where b.companyId = :companyId"
          + " and b.status in (vn.hrmpig.calendar.internal.entity.RoomBookingStatus.PENDING,"
          + " vn.hrmpig.calendar.internal.entity.RoomBookingStatus.CONFIRMED)"
          + " and b.startAt < :to and b.endAt > :from"
          + " order by b.startAt asc, b.id asc")
  List<RoomBooking> findLiveInCompany(
      @Param("companyId") UUID companyId, @Param("from") Instant from, @Param("to") Instant to);

  /** Live bookings of one room overlapping {@code [from, to)}. */
  @Query(
      "select b from RoomBooking b where b.roomId = :roomId"
          + " and b.status in (vn.hrmpig.calendar.internal.entity.RoomBookingStatus.PENDING,"
          + " vn.hrmpig.calendar.internal.entity.RoomBookingStatus.CONFIRMED)"
          + " and b.startAt < :to and b.endAt > :from"
          + " order by b.startAt asc")
  List<RoomBooking> findLiveInRoom(
      @Param("roomId") UUID roomId, @Param("from") Instant from, @Param("to") Instant to);

  /** Bookings made by {@code accountId} ending after {@code from}, soonest first. */
  List<RoomBooking> findByCompanyIdAndBookerAccountIdAndEndAtAfterOrderByStartAtAsc(
      UUID companyId, UUID accountId, Instant from);

  /** The booking routed through workflow request {@code requestId}. */
  Optional<RoomBooking> findByRequestId(UUID requestId);

  /** Whether any booking used the room (then it is deactivated, not deleted). */
  boolean existsByRoomId(UUID roomId);
}
