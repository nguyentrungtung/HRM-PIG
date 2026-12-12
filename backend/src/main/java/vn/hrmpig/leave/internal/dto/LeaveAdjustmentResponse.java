package vn.hrmpig.leave.internal.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Manual leave adjustment entry (US-18).
 *
 * @param id adjustment id
 * @param employeeId employee
 * @param year calendar year
 * @param deltaDays signed days delta
 * @param reason explanation
 * @param createdBy actor account id
 * @param createdAt timestamp
 */
public record LeaveAdjustmentResponse(
    UUID id,
    UUID employeeId,
    int year,
    BigDecimal deltaDays,
    String reason,
    UUID createdBy,
    Instant createdAt) {}
