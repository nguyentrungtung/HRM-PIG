package vn.hrmpig.identity;

/**
 * Authorities computed from the caller's roles on every request (TASK-015) and the
 * {@code @PreAuthorize} expressions built on them. The system administrator may do everything.
 */
public final class IdentityPermissions {

  /** May see sensitive fields unmasked (BR-03). */
  public static final String SENSITIVE_VIEW = "SENSITIVE:VIEW";

  /** Authority for re-identifying pseudonymized employee records (US-52, BR-43). */
  public static final String PRIVACY_REIDENTIFY_AUTHORITY = "PRIVACY:VIEW";

  /**
   * Only non-system-admin accounts holding {@code PRIVACY:VIEW} may re-identify records (BR-43,
   * SEC-18).
   */
  public static final String PRIVACY_REIDENTIFY =
      "!hasRole('SYSTEM_ADMIN') and hasAuthority('PRIVACY:VIEW')";

  /** List roles and accounts. */
  public static final String USERS_VIEW = "hasRole('SYSTEM_ADMIN') or hasAuthority('USERS:VIEW')";

  /** Create roles and accounts. */
  public static final String USERS_CREATE =
      "hasRole('SYSTEM_ADMIN') or hasAuthority('USERS:CREATE')";

  /** Change roles, assignments, lock / unlock accounts. */
  public static final String USERS_UPDATE =
      "hasRole('SYSTEM_ADMIN') or hasAuthority('USERS:UPDATE')";

  /** Delete roles. */
  public static final String USERS_DELETE =
      "hasRole('SYSTEM_ADMIN') or hasAuthority('USERS:DELETE')";

  private IdentityPermissions() {}

  /** The authority of an action on a feature, e.g. {@code EMPLOYEES:VIEW}. */
  public static String authority(Feature feature, Action action) {
    return feature.name() + ":" + action.name();
  }
}
