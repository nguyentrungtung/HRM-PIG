package vn.hrmpig.notification.internal.dto;

import java.time.Instant;
import java.util.UUID;
import vn.hrmpig.notification.internal.entity.NotificationKind;

/**
 * Minimal real-time SSE event payload (ADR-0024). Carries no PII (no title, body, or names);
 * clients resync unread count and notification lists through REST endpoints.
 */
public record NotificationStreamEvent(
    NotificationStreamReason reason,
    NotificationKind kind,
    UUID notificationId,
    Instant occurredAt) {}
