package vn.hrmpig.leave.internal.dto;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Annual-leave policy of a company (US-18).
 *
 * @param companyId company
 * @param baseDays base annual leave days
 * @param seniorityBonusDays bonus days per seniority step
 * @param seniorityStepYears years per seniority step
 * @param accrueMonthly monthly accrual flag
 * @param carryOverExpiryMonth expiry month (1..12)
 * @param carryOverExpiryDay expiry day (1..31)
 * @param version optimistic-lock version
 */
public record LeavePolicyResponse(
    UUID companyId,
    BigDecimal baseDays,
    BigDecimal seniorityBonusDays,
    int seniorityStepYears,
    boolean accrueMonthly,
    int carryOverExpiryMonth,
    int carryOverExpiryDay,
    long version) {}
