package vn.hrmpig.shared.cache;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.support.NoOpCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.GenericJacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;
import tools.jackson.databind.jsontype.BasicPolymorphicTypeValidator;
import vn.hrmpig.shared.redis.RedisKeys;

/**
 * Builds the single {@link CacheManager} (ADR-0011): no-op when {@code app.cache.enabled=false},
 * otherwise Redis with JSON values, per-cache TTL and per-cache switch.
 */
@Configuration(proxyBeanMethods = false)
@EnableCaching
@EnableConfigurationProperties(CacheProperties.class)
class CacheConfig {

  @Bean
  CacheManager cacheManager(CacheProperties properties, RedisConnectionFactory connectionFactory) {
    if (!properties.enabled()) {
      return new NoOpCacheManager();
    }
    RedisCacheConfiguration defaults = baseConfiguration().entryTtl(properties.defaultTtl());
    Map<String, RedisCacheConfiguration> perCache = new HashMap<>();
    properties
        .specs()
        .forEach((name, spec) -> {
          if (spec.ttl() != null) {
            perCache.put(name, defaults.entryTtl(spec.ttl()));
          }
        });
    RedisCacheManager redis =
        RedisCacheManager.builder(connectionFactory)
            .cacheDefaults(defaults)
            .withInitialCacheConfigurations(perCache)
            .transactionAware()
            .build();
    redis.afterPropertiesSet();
    Set<String> disabled =
        properties.specs().entrySet().stream()
            .filter(e -> e.getValue().isDisabled())
            .map(Map.Entry::getKey)
            .collect(Collectors.toUnmodifiableSet());
    return new ToggleableCacheManager(redis, disabled);
  }

  private static RedisCacheConfiguration baseConfiguration() {
    return RedisCacheConfiguration.defaultCacheConfig()
        .prefixCacheNameWith(RedisKeys.CACHE_PREFIX)
        .serializeValuesWith(SerializationPair.fromSerializer(valueSerializer()));
  }

  static GenericJacksonJsonRedisSerializer valueSerializer() {
    BasicPolymorphicTypeValidator types =
        BasicPolymorphicTypeValidator.builder()
            .allowIfSubType("vn.hrmpig.")
            .allowIfSubType("java.util.")
            .allowIfSubType("java.time.")
            .allowIfSubType("java.math.")
            .allowIfSubType("java.lang.")
            .build();
    return GenericJacksonJsonRedisSerializer.builder()
        .enableDefaultTyping(types)
        .enableSpringCacheNullValueSupport()
        .build();
  }
}
