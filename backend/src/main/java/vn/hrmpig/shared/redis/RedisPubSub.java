package vn.hrmpig.shared.redis;

import java.util.function.Consumer;

/**
 * Cross-instance publish/subscribe transport over Redis Pub/Sub (ADR-0011, ADR-0024). Lives in
 * {@code shared.redis} so feature modules never depend on {@code org.springframework.data.redis}.
 */
public interface RedisPubSub {

  /** Publishes a UTF-8 message to {@code channel}. */
  void publish(String channel, String message);

  /**
   * Subscribes to UTF-8 messages on {@code channel}. Closing the returned handle unsubscribes the
   * listener.
   */
  AutoCloseable subscribe(String channel, Consumer<String> listener);
}
