package vn.hrmpig.payroll.internal.dto;

import java.util.UUID;

/** Minimal active employee item returned by the payroll-scoped dry-run employee picker. */
public record PayrollEmployeeOption(UUID id, String code, String fullName) {}
