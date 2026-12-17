package vn.hrmpig.notification.internal.service;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Timing and capacity limits for notification SSE streams (ADR-0024). */
@ConfigurationProperties(prefix = "app.notification.sse")
record NotificationSseProperties(
    Duration timeout,
    Duration heartbeatInterval,
    int maxConnectionsPerAccount,
    int maxTotalConnections) {

  private static final Duration DEFAULT_TIMEOUT = Duration.ofMinutes(4);
  private static final Duration DEFAULT_HEARTBEAT = Duration.ofSeconds(25);
  private static final int DEFAULT_MAX_PER_ACCOUNT = 5;
  private static final int DEFAULT_MAX_TOTAL = 2000;

  NotificationSseProperties {
    timeout =
        timeout == null || timeout.isNegative() || timeout.isZero() ? DEFAULT_TIMEOUT : timeout;
    heartbeatInterval =
        heartbeatInterval == null || heartbeatInterval.isNegative() || heartbeatInterval.isZero()
            ? DEFAULT_HEARTBEAT
            : heartbeatInterval;
    maxConnectionsPerAccount =
        maxConnectionsPerAccount <= 0 ? DEFAULT_MAX_PER_ACCOUNT : maxConnectionsPerAccount;
    maxTotalConnections = maxTotalConnections <= 0 ? DEFAULT_MAX_TOTAL : maxTotalConnections;
  }
}
