package vn.hrmpig.shared.cache;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.support.NoOpCache;
import org.springframework.cache.support.NoOpCacheManager;
import org.springframework.data.redis.cache.RedisCache;
import org.springframework.data.redis.connection.RedisConnectionFactory;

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
          assertThat(manager.getCache(CacheNames.ORG_UNIT_TREE)).isInstanceOf(RedisCache.class);
        });
  }

  private static Duration ttl(Cache cache) {
    assertThat(cache).isInstanceOf(RedisCache.class);
    return ((RedisCache) cache)
        .getCacheConfiguration()
        .getTtlFunction()
        .getTimeToLive("key", "value");
  }
}
