package vn.hrmpig.payroll.internal.entity;

import java.time.LocalDate;

/**
 * Editable values of an employee salary milestone (US-33, BR-03). Monetary amounts are non-negative
 * whole VND stored encrypted in {@link EmployeeSalary}.
 */
public record SalaryValues(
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
    String note) {}
