package vn.hrmpig.payroll.internal.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import vn.hrmpig.payroll.internal.entity.TaxTableType;

/** Configured statutory payroll table response (US-32). */
public record TaxTableResponse(
    UUID id,
    UUID companyId,
    TaxTableType tableType,
    LocalDate effectiveFrom,
    String note,
    InsurancePayload insurance,
    PitPayload pit,
    FamilyDeductionPayload familyDeduction,
    long version,
    Instant updatedAt) {}
