package vn.hrmpig.attendance.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/** Allowed IP CIDRs and GPS geofence configured for an organization unit/branch (US-20, BR-18). */
@Entity
@Table(name = "att_location")
public class AttendanceLocation extends CompanyScopedEntity {

  @Column(name = "unit_id", nullable = false)
  private UUID unitId;

  @JdbcTypeCode(SqlTypes.ARRAY)
  @Column(name = "allowed_cidrs", nullable = false, columnDefinition = "text[]")
  private List<String> allowedCidrs = List.of();

  @Column(name = "latitude")
  private Double latitude;

  @Column(name = "longitude")
  private Double longitude;

  @Column(name = "radius_meters")
  private Integer radiusMeters;

  /** Required by JPA. */
  protected AttendanceLocation() {}

  /** Creates a location configuration for {@code unitId}. */
  public AttendanceLocation(UUID groupId, UUID companyId, UUID unitId) {
    super(groupId, companyId);
    this.unitId = unitId;
  }

  /** Replaces IP CIDRs and GPS geofence settings. */
  public void update(
      List<String> allowedCidrs, Double latitude, Double longitude, Integer radiusMeters) {
    this.allowedCidrs = allowedCidrs == null ? List.of() : List.copyOf(allowedCidrs);
    this.latitude = latitude;
    this.longitude = longitude;
    this.radiusMeters = radiusMeters;
  }

  public UUID getUnitId() {
    return unitId;
  }

  public List<String> getAllowedCidrs() {
    return allowedCidrs == null ? List.of() : List.copyOf(allowedCidrs);
  }

  public Double getLatitude() {
    return latitude;
  }

  public Double getLongitude() {
    return longitude;
  }

  public Integer getRadiusMeters() {
    return radiusMeters;
  }
}
