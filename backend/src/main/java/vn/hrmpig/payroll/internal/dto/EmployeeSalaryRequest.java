package vn.hrmpig.payroll.internal.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/** Request payload for creating or updating an employee salary milestone (US-33). */
public record EmployeeSalaryRequest(
    @NotNull LocalDate effectiveFrom,
    @NotNull @Min(0) @Max(999_999_999_999L) Long baseSalary,
    @NotNull @Min(0) @Max(999_999_999_999L) Long insuranceSalary,
    @Min(0) @Max(999_999_999_999L) Long taxableAllowance,
    @Min(0) @Max(999_999_999_999L) Long nonTaxableAllowance,
    @Size(max = 500) String allowanceDetail,
    @Min(0) @Max(50) Integer dependentsCount,
    @Size(max = 50) String bankAccount,
    @Size(max = 120) String bankName,
    @Size(max = 120) String bankBranch,
    @Size(max = 500) String note,
    @Min(0) Long version) {}
