package vn.hrmpig.advance.internal.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import vn.hrmpig.advance.internal.entity.AdvanceCategory;
import vn.hrmpig.advance.internal.entity.AdvanceStatus;

/** Summary row in advance lists. */
public record AdvanceSummaryResponse(
    UUID id,
    UUID companyId,
    String code,
    UUID submitterEmployeeId,
    String submitterName,
    AdvanceCategory category,
    String purpose,
    long requestedAmount,
    Long disbursedAmount,
    LocalDate settlementDueDate,
    AdvanceStatus status,
    boolean overdue,
    Instant createdAt,
    long version) {}
