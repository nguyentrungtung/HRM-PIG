package vn.hrmpig.payroll.internal.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Decrypted employee salary milestone returned to authorized callers with SENSITIVE:VIEW. */
public record EmployeeSalaryResponse(
    UUID id,
    UUID companyId,
    UUID employeeId,
    LocalDate effectiveFrom,
    long baseSalary,
    long insuranceSalary,
    long taxableAllowance,
    long nonTaxableAllowance,
    String allowanceDetail,
    int dependentsCount,
    String bankAccount,
    String bankName,
    String bankBranch,
    String note,
    long version,
    Instant createdAt,
    Instant updatedAt) {}
