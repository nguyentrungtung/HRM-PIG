package vn.hrmpig.calendar.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/**
 * A booking of a meeting room (US-40, US-41). Live bookings of one room never overlap: the database
 * exclusion constraint {@code ex_cal_booking_room_overlap} enforces it (BR-33).
 */
@Entity
@Table(name = "cal_booking")
public class RoomBooking extends CompanyScopedEntity {

  @Column(name = "room_id", nullable = false)
  private UUID roomId;

  @Column(name = "title", nullable = false, length = 200)
  private String title;

  @Column(name = "description", length = 2000)
  private String description;

  @Column(name = "booker_account_id", nullable = false, updatable = false)
  private UUID bookerAccountId;

  @Column(name = "booker_employee_id", nullable = false, updatable = false)
  private UUID bookerEmployeeId;

  @Column(name = "start_at", nullable = false)
  private Instant startAt;

  @Column(name = "end_at", nullable = false)
  private Instant endAt;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 16)
  private RoomBookingStatus status;

  @Column(name = "request_id")
  private UUID requestId;

  @Column(name = "event_id")
  private UUID eventId;

  @Column(name = "rejection_reason", length = 1000)
  private String rejectionReason;

  /** For JPA only. */
  protected RoomBooking() {}

  /** Creates a booking held for {@code bookerAccountId}. */
  public RoomBooking(
      UUID groupId,
      UUID companyId,
      UUID bookerAccountId,
      UUID bookerEmployeeId,
      Details details,
      RoomBookingStatus status) {
    super(groupId, companyId);
    this.bookerAccountId = bookerAccountId;
    this.bookerEmployeeId = bookerEmployeeId;
    this.status = status;
    apply(details);
  }

  /** Editable properties of a booking. */
  public record Details(
      UUID roomId, String title, String description, Instant startAt, Instant endAt) {}

  /** Replaces the editable properties. */
  public final void apply(Details details) {
    this.roomId = details.roomId();
    this.title = details.title();
    this.description = details.description();
    this.startAt = details.startAt();
    this.endAt = details.endAt();
  }

  /** Waits for approval again (slot held) after a time/room change of an approval room. */
  public void awaitApproval(UUID newRequestId) {
    this.status = RoomBookingStatus.PENDING;
    this.requestId = newRequestId;
    this.rejectionReason = null;
  }

  /** Approved or booked in a room without approval. */
  public void confirm() {
    this.status = RoomBookingStatus.CONFIRMED;
  }

  /** Moved to a room without approval: confirmed and detached from its old request. */
  public void confirmWithoutApproval() {
    this.status = RoomBookingStatus.CONFIRMED;
    this.requestId = null;
  }

  /** Rejected by the approver; frees the slot. */
  public void reject(String reason) {
    this.status = RoomBookingStatus.REJECTED;
    this.rejectionReason = reason;
  }

  /** Cancelled by the booker, HR, or the workflow; frees the slot. */
  public void cancel() {
    this.status = RoomBookingStatus.CANCELLED;
  }

  /** Links the request routed for approval. */
  public void linkRequest(UUID id) {
    this.requestId = id;
  }

  /** Links the calendar event shown to the attendees. */
  public void linkEvent(UUID id) {
    this.eventId = id;
  }

  public UUID getRoomId() {
    return roomId;
  }

  public String getTitle() {
    return title;
  }

  public String getDescription() {
    return description;
  }

  public UUID getBookerAccountId() {
    return bookerAccountId;
  }

  public UUID getBookerEmployeeId() {
    return bookerEmployeeId;
  }

  public Instant getStartAt() {
    return startAt;
  }

  public Instant getEndAt() {
    return endAt;
  }

  public RoomBookingStatus getStatus() {
    return status;
  }

  public UUID getRequestId() {
    return requestId;
  }

  public UUID getEventId() {
    return eventId;
  }

  public String getRejectionReason() {
    return rejectionReason;
  }
}
