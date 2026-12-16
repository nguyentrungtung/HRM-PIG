package vn.hrmpig.payroll.internal.dto;

import java.math.BigDecimal;

/** Payload of a {@code FAMILY_DEDUCTION} statutory deduction table (BR-28, US-32). */
public record FamilyDeductionPayload(BigDecimal selfDeduction, BigDecimal dependentDeduction) {}
