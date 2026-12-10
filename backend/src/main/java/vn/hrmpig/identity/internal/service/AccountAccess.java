package vn.hrmpig.identity.internal.service;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import vn.hrmpig.identity.DataScope;

/**
 * What an account may do and see, recomputed after any role / assignment change (cached in {@code
 * role-permissions}). Whether the account may still log in is read fresh on every request.
 *
 * @param accountId the account
 * @param active the account was ACTIVE when computed
 * @param systemAdmin sees and manages the whole group
 * @param authorities {@code FEATURE:ACTION} union of the roles, plus {@code SENSITIVE:VIEW}
 * @param companyAuthorities the same, per company of the roles: rights never cross companies
 * @param scope data scope, union of the assignments
 */
public record AccountAccess(
    UUID accountId,
    boolean active,
    boolean systemAdmin,
    Set<String> authorities,
    Map<UUID, Set<String>> companyAuthorities,
    DataScope scope) {

  /** Copies the collections so the access cannot change after it is built. */
  public AccountAccess {
    authorities = new HashSet<>(authorities);
    Map<UUID, Set<String>> copy = new HashMap<>();
    companyAuthorities.forEach((company, held) -> copy.put(company, new HashSet<>(held)));
    companyAuthorities = copy;
  }

  /** An account that may not use the system any more. */
  public static AccountAccess inactive(UUID accountId) {
    return new AccountAccess(accountId, false, false, Set.of(), Map.of(), DataScope.none());
  }

  /** Authorities the account holds through roles of {@code companyId}. */
  public Set<String> authoritiesIn(UUID companyId) {
    return Set.copyOf(companyAuthorities.getOrDefault(companyId, Set.of()));
  }

  /** Every company where the account holds a role. */
  public Set<UUID> companies() {
    Set<UUID> all = new HashSet<>(companyAuthorities.keySet());
    all.addAll(scope.companyIds());
    return all;
  }
}
