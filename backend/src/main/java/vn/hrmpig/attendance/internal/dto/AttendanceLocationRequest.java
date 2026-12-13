package vn.hrmpig.attendance.internal.dto;

import jakarta.validation.constraints.Min;
import java.util.List;

/** Upsert request for branch/unit attendance location rules (US-20, BR-18). */
public record AttendanceLocationRequest(
    List<String> allowedCidrs,
    Double latitude,
    Double longitude,
    Integer radiusMeters,
    @Min(0) Long version) {

  /** Normalizes null list to empty. */
  public AttendanceLocationRequest {
    allowedCidrs = allowedCidrs == null ? List.of() : List.copyOf(allowedCidrs);
  }
}
