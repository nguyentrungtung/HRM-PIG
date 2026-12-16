package vn.hrmpig.calendar.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.UuidGenerator;
import vn.hrmpig.shared.tenant.TenantFilters;

/** Explicit unit or employee invitee attached to a targeted company calendar event. */
@Entity
@Table(name = "cal_attendee")
@Filter(name = TenantFilters.GROUP)
@Filter(name = TenantFilters.COMPANY)
public class CalendarAttendee {

  @Id
  @GeneratedValue
  @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
  private UUID id;

  @Column(name = "group_id", nullable = false, updatable = false)
  private UUID groupId;

  @Column(name = "company_id", nullable = false, updatable = false)
  private UUID companyId;

  @Column(name = "event_id", nullable = false, updatable = false)
  private UUID eventId;

  @Enumerated(EnumType.STRING)
  @Column(name = "target_type", nullable = false, updatable = false, length = 16)
  private AttendeeTargetType targetType;

  @Column(name = "target_id", nullable = false, updatable = false)
  private UUID targetId;

  /** For JPA only. */
  protected CalendarAttendee() {}

  /** Creates an invitee row for an event. */
  public CalendarAttendee(
      UUID groupId, UUID companyId, UUID eventId, AttendeeTargetType targetType, UUID targetId) {
    this.groupId = groupId;
    this.companyId = companyId;
    this.eventId = eventId;
    this.targetType = targetType;
    this.targetId = targetId;
  }

  public UUID getId() {
    return id;
  }

  public UUID getGroupId() {
    return groupId;
  }

  public UUID getCompanyId() {
    return companyId;
  }

  public UUID getEventId() {
    return eventId;
  }

  public AttendeeTargetType getTargetType() {
    return targetType;
  }

  public UUID getTargetId() {
    return targetId;
  }
}
