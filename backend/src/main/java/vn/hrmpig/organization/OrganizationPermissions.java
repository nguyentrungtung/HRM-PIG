package vn.hrmpig.organization;

/** {@code @PreAuthorize} expressions of the organization module. */
public final class OrganizationPermissions {

  /** Manage companies and unit trees: the system administrator until roles exist (Q3, TASK-015). */
  public static final String MANAGE = "hasRole('SYSTEM_ADMIN')";

  /**
   * Read companies and unit trees: any signed-in user, limited to their companies by the tenant
   * context and RLS (TASK-017: forms pick a company and a unit).
   */
  public static final String READ = "isAuthenticated()";

  private OrganizationPermissions() {}
}
