package vn.hrmpig.leave.internal.entity;

import java.math.BigDecimal;

/**
 * Value object grouping the editable fields of {@link LeavePolicy}.
 *
 * @param baseDays base annual days
 * @param seniorityBonusDays bonus days per seniority step
 * @param seniorityStepYears full years per seniority step
 * @param accrueMonthly monthly accrual flag
 * @param carryOverExpiryMonth expiry month (1..12)
 * @param carryOverExpiryDay expiry day (1..31)
 */
public record LeavePolicySettings(
    BigDecimal baseDays,
    BigDecimal seniorityBonusDays,
    int seniorityStepYears,
    boolean accrueMonthly,
    int carryOverExpiryMonth,
    int carryOverExpiryDay) {}
