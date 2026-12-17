package vn.hrmpig.shared.redis;

import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

/** Spring Data Redis implementation of {@link RedisPubSub} (ADR-0011, ADR-0024). */
class SpringRedisPubSub implements RedisPubSub {

  private static final Logger LOG = LoggerFactory.getLogger(SpringRedisPubSub.class);

  private final StringRedisTemplate redisTemplate;
  private final RedisMessageListenerContainer container;

  SpringRedisPubSub(StringRedisTemplate redisTemplate, RedisMessageListenerContainer container) {
    this.redisTemplate = redisTemplate;
    this.container = container;
  }

  @Override
  public void publish(String channel, String message) {
    redisTemplate.convertAndSend(channel, message);
  }

  @Override
  public AutoCloseable subscribe(String channel, Consumer<String> listener) {
    MessageListener adapter =
        (message, pattern) -> {
          String payload = new String(message.getBody(), StandardCharsets.UTF_8);
          try {
            listener.accept(payload);
          } catch (RuntimeException ex) {
            LOG.warn("Redis Pub/Sub listener failed channel={}", channel, ex);
          }
        };
    container.addMessageListener(adapter, ChannelTopic.of(channel));
    return () -> container.removeMessageListener(adapter);
  }
}
