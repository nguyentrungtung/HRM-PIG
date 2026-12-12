package vn.hrmpig.attendance.internal.dto;

/** Optional GPS coordinates sent by browser during web punch (US-20, BR-18). */
public record WebPunchRequest(Double latitude, Double longitude) {}
