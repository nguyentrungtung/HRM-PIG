package vn.hrmpig.attendance.internal.service.punch;

import java.util.List;

/** Pure location specification (IP CIDRs and/or GPS geofence) for web punch matching. */
public record LocationSpec(
    List<String> allowedCidrs, Double latitude, Double longitude, Integer radiusMeters) {

  /** Ensures non-null CIDR list. */
  public LocationSpec {
    allowedCidrs = allowedCidrs == null ? List.of() : List.copyOf(allowedCidrs);
  }
}
