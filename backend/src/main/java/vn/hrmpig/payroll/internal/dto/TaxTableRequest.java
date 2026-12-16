package vn.hrmpig.payroll.internal.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import vn.hrmpig.payroll.internal.entity.TaxTableType;

/** Request to create or update an effective-dated statutory payroll table (US-32). */
public record TaxTableRequest(
    @NotNull TaxTableType tableType,
    @NotNull LocalDate effectiveFrom,
    @Size(max = 500) String note,
    @Valid InsurancePayload insurance,
    @Valid PitPayload pit,
    @Valid FamilyDeductionPayload familyDeduction,
    Long version) {}
