package vn.hrmpig.attendance.internal.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Summary entry of a past timekeeper import batch. */
public record ImportBatchSummaryResponse(
    UUID id,
    UUID mappingId,
    String fileName,
    ImportFormat format,
    LocalDate periodFrom,
    LocalDate periodTo,
    int totalRows,
    int insertedCount,
    int skippedDuplicates,
    int errorCount,
    Instant createdAt) {}
