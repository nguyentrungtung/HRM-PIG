package vn.hrmpig.payroll.internal.dto;

import java.time.Instant;
import java.util.UUID;

/** Summary row in formula version history. */
public record FormulaSetSummaryResponse(
    UUID id,
    int versionNumber,
    boolean active,
    String note,
    String createdByName,
    Instant createdAt,
    int itemCount) {}
