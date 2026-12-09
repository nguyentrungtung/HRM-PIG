package vn.hrmpig.shared.tenant;

import java.util.List;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;

/**
 * The single source of "which companies may I see" (ADR-0003). Business code reads the company from
 * here, never from a request body. {@link #callAs} runs system work (seeding, jobs, tests) with an
 * explicit context.
 */
@Component
public class CurrentTenant {

  private static final ThreadLocal<TenantContext> OVERRIDE = new ThreadLocal<>();

  private final List<TenantResolver> resolvers;

  /** Wires every resolver; the first that knows the caller wins. */
  public CurrentTenant(List<TenantResolver> resolvers) {
    this.resolvers = List.copyOf(resolvers);
  }

  /** The context of the current thread; {@link TenantContext#none()} when nobody is known. */
  public TenantContext get() {
    TenantContext override = OVERRIDE.get();
    if (override != null) {
      return override;
    }
    for (TenantResolver resolver : resolvers) {
      var context = resolver.resolve();
      if (context.isPresent()) {
        return context.get();
      }
    }
    return TenantContext.none();
  }

  /**
   * Runs {@code work} with {@code context}. Start a new transaction inside, so the connection is
   * opened with this context.
   */
  public <T> T callAs(TenantContext context, Supplier<T> work) {
    TenantContext previous = OVERRIDE.get();
    OVERRIDE.set(context);
    try {
      return work.get();
    } finally {
      if (previous == null) {
        OVERRIDE.remove();
      } else {
        OVERRIDE.set(previous);
      }
    }
  }

  /** Same as {@link #callAs} without a result. */
  public void runAs(TenantContext context, Runnable work) {
    callAs(
        context,
        () -> {
          work.run();
          return null;
        });
  }
}
