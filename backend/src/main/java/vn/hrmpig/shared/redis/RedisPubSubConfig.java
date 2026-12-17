package vn.hrmpig.shared.redis;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

/**
 * Wires Redis Pub/Sub inside {@code shared.redis} so {@code ArchitectureTest.redisOnlyInShared}
 * stays enforced (ADR-0011, ADR-0024).
 */
@Configuration(proxyBeanMethods = false)
class RedisPubSubConfig {

  @Bean
  RedisMessageListenerContainer hrmRedisPubSubContainer(RedisConnectionFactory connectionFactory) {
    RedisMessageListenerContainer container = new RedisMessageListenerContainer();
    container.setConnectionFactory(connectionFactory);
    return container;
  }

  @Bean
  RedisPubSub redisPubSub(
      StringRedisTemplate stringRedisTemplate,
      RedisMessageListenerContainer hrmRedisPubSubContainer) {
    return new SpringRedisPubSub(stringRedisTemplate, hrmRedisPubSubContainer);
  }
}
