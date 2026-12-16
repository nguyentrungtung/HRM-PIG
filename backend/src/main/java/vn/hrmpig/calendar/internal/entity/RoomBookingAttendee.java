package vn.hrmpig.calendar.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.UuidGenerator;
import vn.hrmpig.shared.tenant.TenantFilters;

/** An employee invited to a room booking (US-40). */
@Entity
@Table(name = "cal_booking_attendee")
@Filter(name = TenantFilters.GROUP)
@Filter(name = TenantFilters.COMPANY)
public class RoomBookingAttendee {

  @Id
  @GeneratedValue
  @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
  private UUID id;

  @Column(name = "group_id", nullable = false, updatable = false)
  private UUID groupId;

  @Column(name = "company_id", nullable = false, updatable = false)
  private UUID companyId;

  @Column(name = "booking_id", nullable = false, updatable = false)
  private UUID bookingId;

  @Column(name = "employee_id", nullable = false, updatable = false)
  private UUID employeeId;

  /** For JPA only. */
  protected RoomBookingAttendee() {}

  /** Invites {@code employeeId} to {@code bookingId}. */
  public RoomBookingAttendee(UUID groupId, UUID companyId, UUID bookingId, UUID employeeId) {
    this.groupId = groupId;
    this.companyId = companyId;
    this.bookingId = bookingId;
    this.employeeId = employeeId;
  }

  public UUID getId() {
    return id;
  }

  public UUID getBookingId() {
    return bookingId;
  }

  public UUID getEmployeeId() {
    return employeeId;
  }
}
