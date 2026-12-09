package vn.hrmpig.shared.cache;

/**
 * The only place where cache names are declared (ADR-0011). TTL/toggles live in app.cache.specs.
 */
public final class CacheNames {

  public static final String ORG_UNIT_TREE = "org-unit-tree";
  public static final String ROLE_PERMISSIONS = "role-permissions";
  public static final String COMPANY_SETTINGS = "company-settings";
  public static final String LEAVE_TYPES = "leave-types";

  private CacheNames() {}
}
