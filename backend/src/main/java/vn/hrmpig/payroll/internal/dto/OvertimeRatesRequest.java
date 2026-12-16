package vn.hrmpig.payroll.internal.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** Request to update company overtime multipliers in percent (BR-27). */
public record OvertimeRatesRequest(
    @Min(100) @Max(1000) int weekdayRate,
    @Min(100) @Max(1000) int weeklyOffRate,
    @Min(100) @Max(1000) int holidayRate,
    Long version) {}
