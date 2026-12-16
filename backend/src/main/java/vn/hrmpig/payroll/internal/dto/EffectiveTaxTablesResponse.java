package vn.hrmpig.payroll.internal.dto;

/** Effective insurance, PIT, and family deduction tables resolved for one month (US-32). */
public record EffectiveTaxTablesResponse(
    String month,
    TaxTableResponse insurance,
    TaxTableResponse pit,
    TaxTableResponse familyDeduction) {}
