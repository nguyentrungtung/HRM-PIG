package vn.hrmpig.attendance.internal.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;

/** Optional GPS coordinates sent by browser during web punch (US-20, BR-18). */
public record WebPunchRequest(
    @DecimalMin("-90") @DecimalMax("90") Double latitude,
    @DecimalMin("-180") @DecimalMax("180") Double longitude) {}
