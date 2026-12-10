package vn.hrmpig.identity.internal.service;

import java.util.Set;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.DataScope.CompanyReach;
import vn.hrmpig.identity.Feature;
import vn.hrmpig.identity.IdentityPermissions;
import vn.hrmpig.identity.internal.entity.RoleDefinition;
import vn.hrmpig.identity.internal.entity.RolePermission;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;

/**
 * No privilege escalation (TASK-015 AC7). Someone who is not the system administrator manages users
 * only in a company where they hold the matching {@code USERS:*} permission, and there grants — or
 * changes a role that grants — only what they hold in that same company, within their own data
 * scope there; never the group scope, never their own account or roles.
 */
final class RoleGuard {

  private static final String SYSTEM_ADMIN = "ROLE_SYSTEM_ADMIN";

  private RoleGuard() {}

  /** True when the caller is the system administrator. */
  static boolean callerIsSystemAdmin() {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    return auth != null
        && auth.getAuthorities().stream()
            .map(GrantedAuthority::getAuthority)
            .anyMatch(SYSTEM_ADMIN::equals);
  }

  /** The caller's account id, or {@code null} without a logged-in account. */
  static UUID callerId() {
    AccountAccess caller = caller();
    return caller == null ? null : caller.accountId();
  }

  /** True when the caller may manage users ({@code USERS:action}) in the company. */
  static boolean canManage(UUID companyId, Action action) {
    if (callerIsSystemAdmin()) {
      return true;
    }
    AccountAccess caller = caller();
    return caller != null
        && caller
            .authoritiesIn(companyId)
            .contains(new RolePermission(Feature.USERS, action).authority());
  }

  /** Throws 403 unless the caller may manage users ({@code USERS:action}) in the company. */
  static void checkManages(UUID companyId, Action action) {
    if (callerIsSystemAdmin()) {
      return;
    }
    if (!canManage(companyId, action)) {
      throw new BusinessException(CommonErrorCode.FORBIDDEN, "No user management in this company");
    }
  }

  /**
   * Throws 403 {@code IDENTITY_PRIVILEGE_ESCALATION} when the caller may not grant {@code role} of
   * {@code companyId}, anchored at {@code unitId} (UNIT roles being assigned) or anywhere in the
   * caller's units ({@code unitId == null}: a role definition).
   */
  static void checkGrantable(UUID companyId, RoleDefinition role, UUID unitId) {
    if (callerIsSystemAdmin()) {
      return;
    }
    AccountAccess caller = caller();
    Set<String> held = caller == null ? Set.of() : caller.authoritiesIn(companyId);
    boolean exceeds =
        role.viewSensitive() && !held.contains(IdentityPermissions.SENSITIVE_VIEW)
            || !role.permissions().stream().map(RolePermission::authority).allMatch(held::contains)
            || !reaches(caller == null ? null : reach(caller, companyId), role, unitId);
    if (exceeds) {
      throw escalation();
    }
  }

  /**
   * Throws 403 {@code IDENTITY_PRIVILEGE_ESCALATION} unless the caller may change {@code target}'s
   * account (lock, unlock, roles, invitation): never their own account, and only when everything
   * the target holds, in every company, lies within what the caller holds there.
   */
  static void checkCovers(AccountAccess target, Action action) {
    if (callerIsSystemAdmin()) {
      return;
    }
    AccountAccess caller = caller();
    if (caller == null || outOfReach(caller, target)) {
      throw escalation();
    }
    for (UUID company : target.companies()) {
      checkManages(company, action);
      if (!covered(caller, target, company)) {
        throw escalation();
      }
    }
  }

  /** The system administrator, a group-wide account or the caller's own account. */
  private static boolean outOfReach(AccountAccess caller, AccountAccess target) {
    return target.systemAdmin()
        || target.scope().wholeGroup()
        || target.accountId().equals(caller.accountId());
  }

  /** The target's rights and reach in the company lie within the caller's there. */
  private static boolean covered(AccountAccess caller, AccountAccess target, UUID company) {
    CompanyReach theirs = target.scope().companies().get(company);
    CompanyReach mine = reach(caller, company);
    boolean reachCovered =
        theirs == null
            || mine.wholeCompany()
            || !theirs.wholeCompany() && mine.unitIds().containsAll(theirs.unitIds());
    return reachCovered && caller.authoritiesIn(company).containsAll(target.authoritiesIn(company));
  }

  private static boolean reaches(CompanyReach mine, RoleDefinition role, UUID unitId) {
    if (mine == null) {
      return false;
    }
    return switch (role.scope()) {
      case SELF -> true;
      case UNIT ->
          mine.wholeCompany()
              || (unitId == null ? !mine.unitIds().isEmpty() : mine.unitIds().contains(unitId));
      case COMPANY -> mine.wholeCompany();
      case GROUP -> false;
      default -> false;
    };
  }

  private static CompanyReach reach(AccountAccess caller, UUID companyId) {
    CompanyReach reach = caller.scope().companies().get(companyId);
    return reach == null ? new CompanyReach(false, Set.of(), false) : reach;
  }

  private static AccountAccess caller() {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    return auth != null && auth.getDetails() instanceof AccountAccess access ? access : null;
  }

  private static BusinessException escalation() {
    return new BusinessException(
        IdentityErrorCode.PRIVILEGE_ESCALATION, "You cannot grant more than you hold");
  }
}
