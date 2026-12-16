package vn.hrmpig.reporting;

/** {@code @PreAuthorize} authority expressions for the reporting module (BR-42, US-23, US-51). */
public final class ReportingPermissions {

  /** View and export access/change audit logs. */
  public static final String AUDIT_LOGS_VIEW =
      "hasRole('SYSTEM_ADMIN') or hasAuthority('AUDIT_LOGS:VIEW')";

  /** View and export consolidated HR reports. */
  public static final String REPORTS_VIEW =
      "hasRole('SYSTEM_ADMIN') or hasAuthority('REPORTS:VIEW')";

  private ReportingPermissions() {}
}
