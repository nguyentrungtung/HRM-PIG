package vn.hrmpig.identity.internal.service;

import java.util.Optional;
import java.util.Set;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import vn.hrmpig.shared.tenant.TenantContext;
import vn.hrmpig.shared.tenant.TenantResolver;

/**
 * Tenant context of the logged-in account, read from the session only (no database access). The
 * system administrator sees the whole group; other accounts see no company until roles and data
 * scopes exist (TASK-015).
 */
@Component
class SessionTenantResolver implements TenantResolver {

  @Override
  public Optional<TenantContext> resolve() {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    if (auth == null || !(auth.getPrincipal() instanceof AuthenticatedAccount account)) {
      return Optional.empty();
    }
    if (account.groupId() == null) {
      return Optional.of(TenantContext.none());
    }
    return Optional.of(
        account.systemAdmin()
            ? TenantContext.wholeGroup(account.groupId())
            : TenantContext.companies(account.groupId(), Set.of()));
  }
}
