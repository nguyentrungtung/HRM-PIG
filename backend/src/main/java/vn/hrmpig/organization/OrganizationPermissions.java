package vn.hrmpig.organization;

/** {@code @PreAuthorize} expressions of the organization module. */
public final class OrganizationPermissions {

  /** Manage companies and unit trees: the system administrator until roles exist (Q3, TASK-015). */
  public static final String MANAGE = "hasRole('SYSTEM_ADMIN')";

  private OrganizationPermissions() {}
}
