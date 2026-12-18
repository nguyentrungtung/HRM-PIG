package vn.hrmpig.shared.cache;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.support.NoOpCache;
import org.springframework.cache.support.NoOpCacheManager;
import org.springframework.cache.transaction.TransactionAwareCacheDecorator;
import org.springframework.data.redis.cache.RedisCache;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.GenericJacksonJsonRedisSerializer;

class CacheConfigTest {

  private final ApplicationContextRunner runner =
      new ApplicationContextRunner()
          .withUserConfiguration(CacheConfig.class)
          .withBean(RedisConnectionFactory.class, () -> mock(RedisConnectionFactory.class));

  @Test
  void disabledUsesNoOp() {
    runner
        .withPropertyValues("app.cache.enabled=false")
        .run(ctx ->
            assertThat(ctx.getBean(CacheManager.class)).isInstanceOf(NoOpCacheManager.class));
  }

  @Test
  void enabledAppliesPerCacheTtl() {
    runner
        .withPropertyValues(
            "app.cache.enabled=true",
            "app.cache.default-ttl=10m",
            "app.cache.specs.org-unit-tree.ttl=30m")
        .run(ctx -> {
          CacheManager manager = ctx.getBean(CacheManager.class);
          assertThat(ttl(manager.getCache(CacheNames.ORG_UNIT_TREE)))
              .isEqualTo(Duration.ofMinutes(30));
          assertThat(ttl(manager.getCache(CacheNames.ROLE_PERMISSIONS)))
              .isEqualTo(Duration.ofMinutes(10));
        });
  }

  @Test
  void perCacheDisableIsNoOp() {
    runner
        .withPropertyValues("app.cache.enabled=true", "app.cache.specs.leave-types.enabled=false")
        .run(ctx -> {
          CacheManager manager = ctx.getBean(CacheManager.class);
          assertThat(manager.getCache(CacheNames.LEAVE_TYPES)).isInstanceOf(NoOpCache.class);
          assertThat(manager.getCache(CacheNames.ORG_UNIT_TREE))
              .isInstanceOf(TransactionAwareCacheDecorator.class);
          assertThat(unwrapRedisCache(manager.getCache(CacheNames.ORG_UNIT_TREE)))
              .isInstanceOf(RedisCache.class);
        });
  }

  @Test
  void wrapsRedisCachesAsTransactionAwareAndRoundTripsSnapshots() {
    GenericJacksonJsonRedisSerializer serializer = CacheConfig.valueSerializer();
    SampleSnapshot original =
        new SampleSnapshot(
            UUID.randomUUID(), new ArrayList<>(List.of(6, 7)), new BigDecimal("12.5"));

    byte[] bytes = serializer.serialize(original);
    Object restored = serializer.deserialize(bytes);

    assertThat(restored).isEqualTo(original);
  }

  private static Duration ttl(Cache cache) {
    return unwrapRedisCache(cache).getCacheConfiguration().getTtlFunction().getTimeToLive("k", "v");
  }

  private static RedisCache unwrapRedisCache(Cache cache) {
    assertThat(cache).isInstanceOf(TransactionAwareCacheDecorator.class);
    Cache target = ((TransactionAwareCacheDecorator) cache).getTargetCache();
    assertThat(target).isInstanceOf(RedisCache.class);
    return (RedisCache) target;
  }

  record SampleSnapshot(UUID id, ArrayList<Integer> weeklyDaysOff, BigDecimal baseDays) {}
}
