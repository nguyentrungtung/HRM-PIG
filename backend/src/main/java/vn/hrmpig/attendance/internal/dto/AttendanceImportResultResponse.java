package vn.hrmpig.attendance.internal.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Result of importing a timekeeper .xlsx or .csv file (US-21 AC1, AC2, AC3). */
public record AttendanceImportResultResponse(
    UUID batchId,
    String fileName,
    ImportFormat format,
    LocalDate periodFrom,
    LocalDate periodTo,
    int totalRows,
    int insertedCount,
    int skippedDuplicates,
    int errorCount,
    List<ImportRowErrorDto> errors,
    List<UnmatchedCodeDto> unmatchedCodes) {}
