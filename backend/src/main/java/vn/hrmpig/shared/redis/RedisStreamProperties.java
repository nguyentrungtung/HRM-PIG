package vn.hrmpig.shared.redis;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration properties for Redis Streams background job queues ({@code app.redis.streams.*},
 * ADR-0005).
 */
@ConfigurationProperties(prefix = "app.redis.streams")
public record RedisStreamProperties(
    boolean enabled,
    long pollTimeoutMs,
    int maxRetries,
    long retryBackoffMs,
    String deadLetterStream) {

  /** Applies safe defaults when properties are omitted. */
  public RedisStreamProperties {
    if (pollTimeoutMs < 50L) {
      pollTimeoutMs = 1000L;
    }
    if (maxRetries < 1) {
      maxRetries = 5;
    }
    if (retryBackoffMs < 10L) {
      retryBackoffMs = 2000L;
    }
    if (deadLetterStream == null || deadLetterStream.isBlank()) {
      deadLetterStream = "dead";
    }
  }
}
