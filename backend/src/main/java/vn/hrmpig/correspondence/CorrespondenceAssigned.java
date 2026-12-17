package vn.hrmpig.correspondence;

import java.util.UUID;

/**
 * Outbox event published when an incoming letter is assigned to an employee for handling (AC2).
 * Carries identifiers only per ADR-0005.
 */
public record CorrespondenceAssigned(
    UUID letterId, UUID assignmentId, UUID companyId, UUID assigneeAccountId) {}
