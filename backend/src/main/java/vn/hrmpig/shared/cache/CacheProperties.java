package vn.hrmpig.shared.cache;

import java.time.Duration;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * {@code app.cache.*}: global switch, default TTL and per-cache overrides (ADR-0011).
 *
 * @param enabled false turns every cache into a no-op
 * @param defaultTtl TTL of caches without their own value
 * @param specs per-cache TTL and switch, keyed by {@link CacheNames}
 */
@ConfigurationProperties("app.cache")
public record CacheProperties(
    @DefaultValue("true") boolean enabled,
    @DefaultValue("10m") Duration defaultTtl,
    Map<String, Spec> specs) {

  /** Normalises a missing map. */
  public CacheProperties {
    specs = specs == null ? Map.of() : Map.copyOf(specs);
  }

  /**
   * Override for one cache.
   *
   * @param ttl TTL, or null for the default
   * @param enabled false makes this cache a no-op; null means enabled
   */
  public record Spec(Duration ttl, Boolean enabled) {

    boolean isDisabled() {
      return Boolean.FALSE.equals(enabled);
    }
  }
}
