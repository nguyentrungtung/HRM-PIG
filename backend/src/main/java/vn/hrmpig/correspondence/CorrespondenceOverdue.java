package vn.hrmpig.correspondence;

import java.util.UUID;

/**
 * Outbox event published once when an incoming letter assignment becomes overdue (AC3). Carries
 * identifiers only per ADR-0005.
 */
public record CorrespondenceOverdue(
    UUID letterId, UUID assignmentId, UUID companyId, UUID assigneeAccountId) {}
