package vn.hrmpig.attendance.internal.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Single recorded attendance punch (web or imported file). */
public record PunchResponse(
    UUID id,
    UUID employeeId,
    Instant punchedAt,
    LocalDate workDate,
    String source,
    String clientIp,
    Double latitude,
    Double longitude) {}
