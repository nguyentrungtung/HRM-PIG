package vn.hrmpig.payroll.internal.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Current effective salary (at {@code asOf}) and effective-dated history of one employee. */
public record EmployeeSalaryOverviewResponse(
    UUID employeeId,
    LocalDate asOf,
    EmployeeSalaryResponse effective,
    List<EmployeeSalaryResponse> history) {}
