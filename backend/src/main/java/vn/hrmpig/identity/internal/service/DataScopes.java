package vn.hrmpig.identity.internal.service;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import vn.hrmpig.identity.DataScope;
import vn.hrmpig.identity.DataScope.CompanyReach;
import vn.hrmpig.identity.internal.entity.RoleScope;

/** Union of the reach of every assignment (BR-02: several roles → the union of their rights). */
final class DataScopes {

  private DataScopes() {}

  /**
   * One assignment, resolved.
   *
   * @param companyId company of the role
   * @param scope scope of the role
   * @param units the assigned unit and its sub-units (UNIT scope only)
   */
  record Grant(UUID companyId, RoleScope scope, Set<UUID> units) {}

  /** The combined scope of {@code grants}. */
  static DataScope union(List<Grant> grants) {
    boolean wholeGroup = false;
    Map<UUID, Boolean> whole = new HashMap<>();
    Map<UUID, Set<UUID>> units = new HashMap<>();
    Map<UUID, Boolean> self = new HashMap<>();
    for (Grant grant : grants) {
      UUID company = grant.companyId();
      units.computeIfAbsent(company, c -> new HashSet<>());
      switch (grant.scope()) {
        case GROUP -> wholeGroup = true;
        case COMPANY -> whole.put(company, true);
        case UNIT -> units.get(company).addAll(grant.units());
        case SELF -> self.put(company, true);
        default -> throw new IllegalStateException("Unknown scope " + grant.scope());
      }
    }
    Map<UUID, CompanyReach> companies = new HashMap<>();
    for (UUID company : units.keySet()) {
      companies.put(
          company,
          new CompanyReach(
              whole.getOrDefault(company, false),
              units.get(company),
              self.getOrDefault(company, false)));
    }
    return new DataScope(wholeGroup, companies);
  }
}
