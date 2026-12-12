package vn.hrmpig.leave.internal.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Leave balance row of one employee in one year (US-18).
 *
 * @param employeeId employee id
 * @param employeeCode employee code
 * @param employeeName full name
 * @param unitId primary unit
 * @param hireDate date hired
 * @param year calendar year
 * @param annualQuota full-year quota including seniority bonus
 * @param entitled accrued entitlement as of today
 * @param carriedOver active carry-over from previous year (0 after expiry date)
 * @param adjusted net manual adjustments
 * @param used total days taken in the year
 * @param remaining days still available to take
 */
public record LeaveBalanceResponse(
    UUID employeeId,
    String employeeCode,
    String employeeName,
    UUID unitId,
    LocalDate hireDate,
    int year,
    BigDecimal annualQuota,
    BigDecimal entitled,
    BigDecimal carriedOver,
    BigDecimal adjusted,
    BigDecimal used,
    BigDecimal remaining) {}
