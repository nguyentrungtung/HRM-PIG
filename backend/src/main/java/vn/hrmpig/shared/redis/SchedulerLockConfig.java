package vn.hrmpig.shared.redis;

import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.provider.redis.spring.RedisLockProvider;
import net.javacrumbs.shedlock.spring.annotation.EnableSchedulerLock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;

/**
 * Distributed lock configuration for {@code @Scheduled} jobs using Redis (ADR-0005, SOLUTION.md
 * §7c). Lives inside {@code shared.redis} to uphold {@code ArchitectureTest.redisOnlyInShared}.
 */
@Configuration(proxyBeanMethods = false)
@EnableSchedulerLock(defaultLockAtMostFor = "PT5M")
class SchedulerLockConfig {

  @Bean
  LockProvider lockProvider(RedisConnectionFactory connectionFactory) {
    return new RedisLockProvider(connectionFactory, "hrm", RedisKeys.LOCK_PREFIX);
  }
}
