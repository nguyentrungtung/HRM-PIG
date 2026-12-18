package vn.hrmpig.support;

import java.security.SecureRandom;
import java.util.Base64;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Real PostgreSQL 16 + Redis 7, started once for every integration test. Wired like production
 * (TASK-013 Q2): Flyway migrates as the owner, the application connects as {@code hrm_app}, so
 * row-level security applies to every test.
 */
public abstract class IntegrationTestSupport {

  /** Password of {@code hrm_app} in tests. */
  public static final String APP_DB_PASSWORD = "app-db-password-for-tests"; // kit:allow-secret

  /** Shared PostgreSQL. */
  protected static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer("postgres:16-alpine")
          .withCommand("postgres", "-c", "max_connections=300");

  /** Shared Redis. */
  protected static final GenericContainer<?> REDIS =
      new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

  /**
   * Field keys of this test run: random, but one pair for the whole JVM so every cached Spring
   * context reads what another one encrypted in the shared database.
   */
  private static final String[] FIELD_KEYS = {randomKey(), randomKey(), randomKey()};

  static {
    POSTGRES.start();
    REDIS.start();
  }

  @DynamicPropertySource
  static void containers(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
    registry.add("spring.datasource.username", () -> "hrm_app");
    registry.add("spring.datasource.password", () -> APP_DB_PASSWORD);
    registry.add("spring.datasource.hikari.maximum-pool-size", () -> "5");
    registry.add("spring.flyway.user", POSTGRES::getUsername);
    registry.add("spring.flyway.password", POSTGRES::getPassword);
    registry.add("spring.flyway.placeholders.app_db_password", () -> APP_DB_PASSWORD);
    registry.add("app.crypto.field.enc-key", () -> FIELD_KEYS[0]);
    registry.add("app.crypto.field.hmac-key", () -> FIELD_KEYS[1]);
    registry.add("app.crypto.reid.key", () -> FIELD_KEYS[2]);
    registry.add("app.crypto.reid.key-version", () -> "1");
    registry.add(
        "spring.data.redis.url",
        () -> "redis://" + REDIS.getHost() + ":" + REDIS.getMappedPort(6379) + "/0");
    registry.add("app.redis.streams.poll-timeout-ms", () -> "100");
    registry.add("app.redis.streams.retry-backoff-ms", () -> "25");
  }

  private static String randomKey() {
    byte[] key = new byte[32];
    new SecureRandom().nextBytes(key);
    return Base64.getEncoder().encodeToString(key);
  }
}
