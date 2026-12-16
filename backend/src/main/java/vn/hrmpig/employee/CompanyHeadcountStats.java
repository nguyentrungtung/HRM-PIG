package vn.hrmpig.employee;

import java.util.UUID;

/**
 * Monthly headcount, contract structure and expiring-contract stats for one company (US-23).
 *
 * @param companyId company id
 * @param opening headcount at start of period
 * @param joined employees hired during the period
 * @param left employees leaving during the period
 * @param closing headcount at end of period ({@code opening + joined - left})
 * @param expiringContracts active non-terminated contracts ending within 30 days of {@code asOf}
 * @param probationContracts closing employees on a probation contract at {@code asOf}
 * @param fixedTermContracts closing employees on a fixed-term contract at {@code asOf}
 * @param indefiniteContracts closing employees on an indefinite contract at {@code asOf}
 * @param noContractCount closing employees with no active contract at {@code asOf}
 */
public record CompanyHeadcountStats(
    UUID companyId,
    long opening,
    long joined,
    long left,
    long closing,
    long expiringContracts,
    long probationContracts,
    long fixedTermContracts,
    long indefiniteContracts,
    long noContractCount) {}
