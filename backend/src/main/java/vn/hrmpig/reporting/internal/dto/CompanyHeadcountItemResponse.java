package vn.hrmpig.reporting.internal.dto;

import java.util.UUID;

/**
 * Headcount and contract metrics for one company (or the group total row when {@code companyId ==
 * null}).
 */
public record CompanyHeadcountItemResponse(
    UUID companyId,
    String companyCode,
    String companyName,
    String companyStatus,
    long opening,
    long joined,
    long left,
    long closing,
    double turnoverRatePct,
    long expiringContracts,
    ContractBreakdownResponse contracts) {}
