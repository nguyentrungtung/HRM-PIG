package vn.hrmpig.shared.tenant;

import java.util.Optional;

/**
 * Works out the {@link TenantContext} of the current request; implemented by the module that knows
 * the logged-in user (identity). Must not touch the database: it runs while a connection is opened.
 */
public interface TenantResolver {

  /** The caller's context, or empty when this resolver does not know the caller. */
  Optional<TenantContext> resolve();
}
