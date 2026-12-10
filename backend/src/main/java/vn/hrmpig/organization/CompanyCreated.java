package vn.hrmpig.organization;

import java.util.UUID;

/**
 * Published inside the transaction that creates a company; synchronous listeners (the template
 * roles of TASK-015 Q1) run in the same transaction.
 *
 * @param companyId the new company
 * @param groupId its group
 */
public record CompanyCreated(UUID companyId, UUID groupId) {}
