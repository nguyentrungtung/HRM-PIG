package vn.hrmpig.payroll;

import java.util.UUID;

/**
 * Outbox domain event emitted when a payroll run is closed and payslips are published (BR-29,
 * BR-30, AC10, ADR-0005). Carries identifiers and month only — never salary amounts or PII.
 *
 * @param runId closed payroll run id
 * @param companyId owning company id
 * @param month payroll month formatted as {@code YYYY-MM}
 */
public record PayrollRunClosed(UUID runId, UUID companyId, String month) {}
