package vn.hrmpig.payroll;

import java.time.LocalDate;
import java.util.UUID;

/** Effective-dated employee salary snapshot for payroll calculation (TASK-075, TASK-076). */
public record EffectiveEmployeeSalary(
    UUID id,
    UUID employeeId,
    LocalDate effectiveFrom,
    long baseSalary,
    long insuranceSalary,
    long taxableAllowance,
    long nonTaxableAllowance,
    int dependentsCount) {}
