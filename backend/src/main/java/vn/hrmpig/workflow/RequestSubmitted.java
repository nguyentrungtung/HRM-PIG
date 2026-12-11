package vn.hrmpig.workflow;

import java.util.Set;
import java.util.UUID;

/**
 * A request was sent (US-13). The first step that needs a decision names who may take it; the
 * notification of TASK-030 listens to this. It carries ids only (ADR-0005).
 *
 * @param requestId the request
 * @param companyId its company
 * @param approverAccountIds accounts that may decide the first open step; empty when no step needed
 *     a decision
 */
public record RequestSubmitted(UUID requestId, UUID companyId, Set<UUID> approverAccountIds) {}
