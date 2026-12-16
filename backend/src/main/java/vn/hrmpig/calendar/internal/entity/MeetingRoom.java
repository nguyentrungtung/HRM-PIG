package vn.hrmpig.calendar.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/**
 * A bookable meeting room of a company (US-40); {@code requiresApproval} routes bookings (US-41).
 */
@Entity
@Table(name = "cal_room")
public class MeetingRoom extends CompanyScopedEntity {

  @Column(name = "name", nullable = false, length = 120)
  private String name;

  @Column(name = "capacity", nullable = false)
  private int capacity;

  @Column(name = "equipment", length = 500)
  private String equipment;

  @Column(name = "location", length = 200)
  private String location;

  @Column(name = "requires_approval", nullable = false)
  private boolean requiresApproval;

  @Column(name = "active", nullable = false)
  private boolean active;

  /** For JPA only. */
  protected MeetingRoom() {}

  /** Creates a room. */
  public MeetingRoom(UUID groupId, UUID companyId, Details details) {
    super(groupId, companyId);
    apply(details);
  }

  /** Editable properties of a room. */
  public record Details(
      String name,
      int capacity,
      String equipment,
      String location,
      boolean requiresApproval,
      boolean active) {}

  /** Replaces the editable properties. */
  public final void apply(Details details) {
    this.name = details.name();
    this.capacity = details.capacity();
    this.equipment = details.equipment();
    this.location = details.location();
    this.requiresApproval = details.requiresApproval();
    this.active = details.active();
  }

  /** Stops new bookings while keeping the history. */
  public void deactivate() {
    this.active = false;
  }

  public String getName() {
    return name;
  }

  public int getCapacity() {
    return capacity;
  }

  public String getEquipment() {
    return equipment;
  }

  public String getLocation() {
    return location;
  }

  public boolean isRequiresApproval() {
    return requiresApproval;
  }

  public boolean isActive() {
    return active;
  }
}
