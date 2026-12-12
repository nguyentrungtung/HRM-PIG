package vn.hrmpig.leave.internal.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/**
 * Payload to configure a company's annual-leave policy (US-18).
 *
 * @param baseDays base annual leave days (>= 0, step 0.5)
 * @param seniorityBonusDays bonus days per seniority step (>= 0, step 0.5)
 * @param seniorityStepYears full years per seniority step (>= 1)
 * @param accrueMonthly whether entitlement accrues month by month
 * @param carryOverExpiryMonth month (1..12) when unused carry-over expires
 * @param carryOverExpiryDay day (1..31) when unused carry-over expires
 * @param version expected version (0 when creating the company's first custom policy)
 */
public record LeavePolicyRequest(
    @NotNull @DecimalMin("0.0") @DecimalMax("365.0") BigDecimal baseDays,
    @NotNull @DecimalMin("0.0") @DecimalMax("60.0") BigDecimal seniorityBonusDays,
    @Min(1) @Max(50) int seniorityStepYears,
    boolean accrueMonthly,
    @Min(1) @Max(12) int carryOverExpiryMonth,
    @Min(1) @Max(31) int carryOverExpiryDay,
    long version) {}
