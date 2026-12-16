package vn.hrmpig.payroll;

/**
 * Company overtime multipliers in percent of normal hourly pay (BR-27).
 *
 * @param weekdayRate normal workday multiplier (default 150)
 * @param weeklyOffRate weekly day-off multiplier (default 200)
 * @param holidayRate public holiday multiplier (default 300)
 */
public record OvertimeRatesDto(int weekdayRate, int weeklyOffRate, int holidayRate) {}
