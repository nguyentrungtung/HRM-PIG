package vn.hrmpig.reporting.internal.dto;

/** Active contract structure of closing employees plus employees with no active contract. */
public record ContractBreakdownResponse(
    long probation, long fixedTerm, long indefinite, long noContract) {}
