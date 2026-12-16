package vn.hrmpig.calendar.internal.repository;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.hrmpig.calendar.internal.entity.RoomBookingAttendee;

/** Employees invited to room bookings. */
public interface RoomBookingAttendeeRepository extends JpaRepository<RoomBookingAttendee, UUID> {

  /** Invitees of one booking. */
  List<RoomBookingAttendee> findByBookingId(UUID bookingId);

  /** Whether {@code employeeId} is invited to {@code bookingId}. */
  boolean existsByBookingIdAndEmployeeId(UUID bookingId, UUID employeeId);

  /** Removes the invitees of a booking before replacing them. */
  void deleteByBookingId(UUID bookingId);
}
