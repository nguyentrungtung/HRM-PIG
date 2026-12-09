package vn.hrmpig.shared.cache;

import java.util.Collection;
import java.util.Set;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.support.NoOpCache;

/** Returns a no-op cache for names switched off in {@code app.cache.specs.<name>.enabled}. */
final class ToggleableCacheManager implements CacheManager {

  private final CacheManager delegate;
  private final Set<String> disabled;

  ToggleableCacheManager(CacheManager delegate, Set<String> disabled) {
    this.delegate = delegate;
    this.disabled = Set.copyOf(disabled);
  }

  @Override
  public Cache getCache(String name) {
    return disabled.contains(name) ? new NoOpCache(name) : delegate.getCache(name);
  }

  @Override
  public Collection<String> getCacheNames() {
    return delegate.getCacheNames();
  }
}
