package vn.hrmpig.attendance.internal.dto;

import java.util.List;
import java.util.UUID;

/** Configured IP CIDRs and GPS geofence for a unit/branch. */
public record AttendanceLocationResponse(
    UUID id,
    UUID companyId,
    UUID unitId,
    List<String> allowedCidrs,
    Double latitude,
    Double longitude,
    Integer radiusMeters,
    long version) {}
