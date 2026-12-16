package vn.hrmpig.reporting.internal.dto;

import java.util.UUID;

/** Headcount and contract metrics for one unit of a company (US-23). */
public record UnitHeadcountItemResponse(
    UUID unitId,
    String unitCode,
    String unitName,
    UUID parentId,
    long opening,
    long joined,
    long left,
    long closing,
    double turnoverRatePct,
    long expiringContracts,
    ContractBreakdownResponse contracts) {}
