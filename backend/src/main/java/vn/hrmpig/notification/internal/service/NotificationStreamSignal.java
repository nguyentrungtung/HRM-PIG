package vn.hrmpig.notification.internal.service;

import java.util.Set;
import java.util.UUID;
import vn.hrmpig.notification.internal.dto.NotificationStreamEvent;

/**
 * Ephemeral in-transaction signal relayed to Redis Pub/Sub only after commit ({@code
 * TransactionPhase.AFTER_COMMIT}, ADR-0024). Contains no PII.
 */
record NotificationStreamSignal(
    UUID companyId, Set<UUID> recipientAccountIds, NotificationStreamEvent event) {}
