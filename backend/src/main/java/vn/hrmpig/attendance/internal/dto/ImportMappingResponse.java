package vn.hrmpig.attendance.internal.dto;

import java.util.UUID;

/** Saved timekeeper column-mapping template. */
public record ImportMappingResponse(
    UUID id,
    UUID companyId,
    String name,
    String attendanceCodeColumn,
    String timeMode,
    String datetimeColumn,
    String datetimeFormat,
    String dateColumn,
    String timeColumn,
    String dateFormat,
    String timeFormat,
    int headerRow,
    long version) {}
