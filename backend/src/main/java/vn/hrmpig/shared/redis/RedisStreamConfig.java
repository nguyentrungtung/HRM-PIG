package vn.hrmpig.shared.redis;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * Wires {@link RedisStreamQueue} inside {@code shared.redis} so {@code
 * ArchitectureTest.redisOnlyInShared} stays enforced (ADR-0005, ADR-0011).
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(RedisStreamProperties.class)
class RedisStreamConfig {

  @Bean
  RedisStreamQueue redisStreamQueue(
      StringRedisTemplate stringRedisTemplate, RedisStreamProperties properties) {
    return new SpringRedisStreamQueue(stringRedisTemplate, properties);
  }
}
