package vn.hrmpig.payroll.internal.dto;

import java.util.UUID;

/** Company overtime multipliers in percent of normal hourly pay (BR-27). */
public record OvertimeRatesResponse(
    UUID companyId, int weekdayRate, int weeklyOffRate, int holidayRate, Long version) {}
