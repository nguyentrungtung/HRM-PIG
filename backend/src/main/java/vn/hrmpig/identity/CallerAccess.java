package vn.hrmpig.identity;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import vn.hrmpig.identity.DataScope.CompanyReach;

/**
 * What the logged-in account may do, for other modules (TASK-017): rights are checked per company
 * (they never cross companies), data reach follows the {@link DataScope}.
 *
 * @param accountId the account
 * @param email login e-mail, for the audit log
 * @param systemAdmin may do everything in the group
 * @param companyAuthorities {@code FEATURE:ACTION} (and {@code SENSITIVE:VIEW}) per company
 * @param scope data scope, union of the assignments
 */
public record CallerAccess(
    UUID accountId,
    String email,
    boolean systemAdmin,
    Map<UUID, Set<String>> companyAuthorities,
    DataScope scope) {

  /** Copies the rights so they cannot change after they are built. */
  public CallerAccess {
    Map<UUID, Set<String>> copy = new HashMap<>();
    companyAuthorities.forEach((company, held) -> copy.put(company, Set.copyOf(held)));
    companyAuthorities = Map.copyOf(copy);
  }

  /**
   * Whether the caller holds {@code feature:action} in {@code companyId}. A group-scoped role
   * carries its rights to every company of the group.
   */
  public boolean can(UUID companyId, Feature feature, Action action) {
    return holds(companyId, IdentityPermissions.authority(feature, action));
  }

  /** Whether the caller may see sensitive fields of records in {@code companyId} (BR-03). */
  public boolean canViewSensitive(UUID companyId) {
    return holds(companyId, IdentityPermissions.SENSITIVE_VIEW);
  }

  /**
   * Whether a record of {@code companyId} / {@code unitId}, owned by {@code ownerAccountId} (may be
   * null), lies inside the caller's data scope (BR-02).
   */
  public boolean reaches(UUID companyId, UUID unitId, UUID ownerAccountId) {
    if (systemAdmin || scope.wholeGroup()) {
      return true;
    }
    CompanyReach reach = scope.companies().get(companyId);
    if (reach == null) {
      return false;
    }
    return reach.wholeCompany()
        || unitId != null && reach.unitIds().contains(unitId)
        || reach.self() && accountId.equals(ownerAccountId);
  }

  private boolean holds(UUID companyId, String authority) {
    if (systemAdmin) {
      return true;
    }
    if (scope.wholeGroup()) {
      Set<String> all = new HashSet<>();
      companyAuthorities.values().forEach(all::addAll);
      return all.contains(authority);
    }
    return companyAuthorities.getOrDefault(companyId, Set.of()).contains(authority);
  }
}
