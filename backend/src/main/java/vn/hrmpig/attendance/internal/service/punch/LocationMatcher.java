package vn.hrmpig.attendance.internal.service.punch;

import java.util.ArrayList;
import java.util.List;
import vn.hrmpig.attendance.internal.service.AttendanceErrorCode;
import vn.hrmpig.shared.BusinessException;

/** Pure IP CIDR and GPS Haversine matcher for web attendance punches (US-20, BR-18). */
public final class LocationMatcher {

  private static final double EARTH_RADIUS_METERS = 6_371_000.0;
  private static final int MIN_RADIUS_METERS = 10;
  private static final int MAX_RADIUS_METERS = 10_000;

  private LocationMatcher() {}

  /** Validates and normalizes CIDR strings and GPS geofence fields. */
  public static List<String> validate(
      List<String> allowedCidrs, Double latitude, Double longitude, Integer radiusMeters) {
    List<String> normalized = normalizeCidrs(allowedCidrs);
    validateGps(latitude, longitude, radiusMeters);
    return normalized;
  }

  /**
   * Returns true if {@code clientIp} matches any allowed CIDR OR {@code (latitude, longitude)} is
   * within the configured GPS radius.
   */
  public static boolean matches(
      LocationSpec spec, String clientIp, Double latitude, Double longitude) {
    if (spec == null) {
      return false;
    }
    return CidrMatcher.matchesAny(spec.allowedCidrs(), clientIp)
        || matchesGps(spec, latitude, longitude);
  }

  private static List<String> normalizeCidrs(List<String> allowedCidrs) {
    if (allowedCidrs == null) {
      return List.of();
    }
    List<String> normalized = new ArrayList<>();
    for (String raw : allowedCidrs) {
      if (raw == null || raw.isBlank()) {
        continue;
      }
      String trimmed = raw.strip();
      CidrMatcher.validate(trimmed);
      normalized.add(trimmed);
    }
    return List.copyOf(normalized);
  }

  private static void validateGps(Double latitude, Double longitude, Integer radiusMeters) {
    if (latitude == null && longitude == null && radiusMeters == null) {
      return;
    }
    if (latitude == null || longitude == null || radiusMeters == null) {
      throw new BusinessException(
          AttendanceErrorCode.INVALID_LOCATION_CONFIG,
          "Latitude, longitude, and radiusMeters must all be provided together");
    }
    validateGpsBounds(latitude, longitude, radiusMeters);
  }

  private static void validateGpsBounds(double latitude, double longitude, int radiusMeters) {
    if (!inRange(latitude, -90.0, 90.0) || !inRange(longitude, -180.0, 180.0)) {
      throw new BusinessException(
          AttendanceErrorCode.INVALID_LOCATION_CONFIG, "GPS coordinates out of range");
    }
    if (!inRange(radiusMeters, MIN_RADIUS_METERS, MAX_RADIUS_METERS)) {
      throw new BusinessException(
          AttendanceErrorCode.INVALID_LOCATION_CONFIG,
          "Radius must be between 10 and 10000 meters");
    }
  }

  private static boolean inRange(double value, double min, double max) {
    return value >= min && value <= max;
  }

  private static boolean matchesGps(LocationSpec spec, Double lat, Double lon) {
    if (spec.latitude() == null
        || spec.longitude() == null
        || spec.radiusMeters() == null
        || lat == null
        || lon == null) {
      return false;
    }
    return haversineMeters(spec.latitude(), spec.longitude(), lat, lon) <= spec.radiusMeters();
  }

  static double haversineMeters(double lat1, double lon1, double lat2, double lon2) {
    double deltaLat = Math.toRadians(lat2 - lat1);
    double deltaLon = Math.toRadians(lon2 - lon1);
    double a =
        Math.sin(deltaLat / 2) * Math.sin(deltaLat / 2)
            + Math.cos(Math.toRadians(lat1))
                * Math.cos(Math.toRadians(lat2))
                * Math.sin(deltaLon / 2)
                * Math.sin(deltaLon / 2);
    double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    return EARTH_RADIUS_METERS * c;
  }
}
