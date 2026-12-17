package vn.hrmpig.identity.internal.entity;

import static vn.hrmpig.identity.Action.APPROVE;
import static vn.hrmpig.identity.Action.CREATE;
import static vn.hrmpig.identity.Action.DELETE;
import static vn.hrmpig.identity.Action.UPDATE;
import static vn.hrmpig.identity.Action.VIEW;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.Feature;

/** The four roles every company starts with (BR-02, TASK-015 Q1); users edit or copy them. */
public enum RoleTemplate {
  /** Every permission on the company, sensitive data included (BR-03). */
  ADMIN("Quản trị", RoleScope.COMPANY, true, all()),
  /** Runs HR of the company, sensitive data included (BR-03). */
  HR("HR", RoleScope.COMPANY, true, hr()),
  /** Leads a unit: sees its people, approves their requests. */
  MANAGER("Quản lý", RoleScope.UNIT, false, manager()),
  /** Self-service. */
  EMPLOYEE("Nhân viên", RoleScope.SELF, false, employee());

  private final String displayName;
  private final RoleScope scope;
  private final boolean viewSensitive;
  private final Set<RolePermission> permissions;

  RoleTemplate(
      String displayName, RoleScope scope, boolean viewSensitive, Set<RolePermission> permissions) {
    this.displayName = displayName;
    this.scope = scope;
    this.viewSensitive = viewSensitive;
    this.permissions = Set.copyOf(permissions);
  }

  /** Vietnamese name of the role. */
  public String displayName() {
    return displayName;
  }

  /** Data scope. */
  public RoleScope scope() {
    return scope;
  }

  /** May see sensitive fields (BR-03). */
  public boolean viewSensitive() {
    return viewSensitive;
  }

  /** Granted actions. */
  public Set<RolePermission> permissions() {
    return permissions;
  }

  private static Set<RolePermission> all() {
    return Arrays.stream(Feature.values())
        .filter(f -> f != Feature.PRIVACY)
        .flatMap(f -> Arrays.stream(Action.values()).map(a -> new RolePermission(f, a)))
        .collect(Collectors.toSet());
  }

  private static Set<RolePermission> hr() {
    Set<RolePermission> granted = new HashSet<>();
    for (Feature feature :
        new Feature[] {
          Feature.EMPLOYEES,
          Feature.ATTENDANCE,
          Feature.TIMESHEETS,
          Feature.PAYROLL,
          Feature.DOCUMENTS,
          Feature.ANNOUNCEMENTS
        }) {
      for (Action action : Action.values()) {
        granted.add(new RolePermission(feature, action));
      }
    }
    granted.add(new RolePermission(Feature.REQUESTS, VIEW));
    granted.add(new RolePermission(Feature.REQUESTS, APPROVE));
    for (Action action : new Action[] {VIEW, CREATE, UPDATE, DELETE}) {
      granted.add(new RolePermission(Feature.REQUEST_TYPES, action));
    }
    granted.add(new RolePermission(Feature.REPORTS, VIEW));
    for (Action action : new Action[] {VIEW, CREATE, UPDATE, DELETE}) {
      granted.add(new RolePermission(Feature.ASSETS, action));
      granted.add(new RolePermission(Feature.ADVANCES, action));
      granted.add(new RolePermission(Feature.CALENDAR, action));
      granted.add(new RolePermission(Feature.ONBOARDING, action));
      granted.add(new RolePermission(Feature.CORRESPONDENCE, action));
    }
    granted.add(new RolePermission(Feature.ORGANIZATION, VIEW));
    return granted;
  }

  private static Set<RolePermission> manager() {
    return Set.of(
        new RolePermission(Feature.EMPLOYEES, VIEW),
        new RolePermission(Feature.ATTENDANCE, VIEW),
        new RolePermission(Feature.TIMESHEETS, VIEW),
        new RolePermission(Feature.REPORTS, VIEW),
        new RolePermission(Feature.REQUESTS, VIEW),
        new RolePermission(Feature.REQUESTS, APPROVE),
        new RolePermission(Feature.ANNOUNCEMENTS, VIEW),
        new RolePermission(Feature.ORGANIZATION, VIEW),
        new RolePermission(Feature.ADVANCES, VIEW),
        new RolePermission(Feature.ADVANCES, CREATE),
        new RolePermission(Feature.CALENDAR, VIEW),
        new RolePermission(Feature.ONBOARDING, VIEW),
        new RolePermission(Feature.CORRESPONDENCE, VIEW),
        new RolePermission(Feature.CORRESPONDENCE, CREATE),
        new RolePermission(Feature.CORRESPONDENCE, UPDATE));
  }

  private static Set<RolePermission> employee() {
    return Set.of(
        new RolePermission(Feature.EMPLOYEES, VIEW),
        new RolePermission(Feature.REQUESTS, VIEW),
        new RolePermission(Feature.REQUESTS, CREATE),
        new RolePermission(Feature.ATTENDANCE, VIEW),
        new RolePermission(Feature.ATTENDANCE, CREATE),
        new RolePermission(Feature.DOCUMENTS, VIEW),
        new RolePermission(Feature.ANNOUNCEMENTS, VIEW),
        new RolePermission(Feature.ORGANIZATION, VIEW),
        new RolePermission(Feature.ADVANCES, VIEW),
        new RolePermission(Feature.ADVANCES, CREATE),
        new RolePermission(Feature.CALENDAR, VIEW),
        new RolePermission(Feature.ONBOARDING, VIEW),
        new RolePermission(Feature.CORRESPONDENCE, VIEW),
        new RolePermission(Feature.CORRESPONDENCE, CREATE));
  }
}
