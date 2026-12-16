package vn.hrmpig.workflow;

import java.util.Set;
import java.util.UUID;

/**
 * Emitted once per pending approval step when it has waited past the company's configured reminder
 * threshold (US-16, BR-19). Carries ids only (ADR-0005).
 */
public record RequestStepOverdue(
    UUID requestId,
    UUID companyId,
    int stepPosition,
    Set<UUID> approverAccountIds,
    long hoursWaiting) {}
