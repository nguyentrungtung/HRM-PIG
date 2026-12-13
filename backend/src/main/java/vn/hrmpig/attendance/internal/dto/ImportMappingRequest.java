package vn.hrmpig.attendance.internal.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Create/update request for a timekeeper column-mapping template (US-21). */
public record ImportMappingRequest(
    @NotBlank @Size(max = 120) String name,
    @NotBlank @Size(max = 100) String attendanceCodeColumn,
    @NotBlank @Pattern(regexp = "SINGLE|SPLIT") String timeMode,
    @Size(max = 100) String datetimeColumn,
    @Size(max = 60) String datetimeFormat,
    @Size(max = 100) String dateColumn,
    @Size(max = 100) String timeColumn,
    @Size(max = 60) String dateFormat,
    @Size(max = 60) String timeFormat,
    @Min(1) Integer headerRow,
    @Min(0) Long version) {}
