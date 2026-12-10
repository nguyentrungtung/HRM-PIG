package vn.hrmpig.identity.internal.service;

import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import vn.hrmpig.identity.IdentityPermissions;
import vn.hrmpig.identity.internal.entity.RoleDefinition;
import vn.hrmpig.identity.internal.entity.RolePermission;
import vn.hrmpig.identity.internal.entity.RoleScope;
import vn.hrmpig.shared.BusinessException;

/**
 * No privilege escalation (TASK-015 AC7): someone who is not the system administrator may only
 * grant — or change a role that grants — what they hold themselves, and never the group scope.
 */
final class RoleGuard {

  private static final String SYSTEM_ADMIN = "ROLE_SYSTEM_ADMIN";

  private RoleGuard() {}

  /** Throws 403 {@code IDENTITY_PRIVILEGE_ESCALATION} when the caller may not grant this role. */
  static void checkGrantable(RoleDefinition role) {
    Set<String> held = callerAuthorities();
    if (held.contains(SYSTEM_ADMIN)) {
      return;
    }
    boolean exceeds =
        role.scope() == RoleScope.GROUP
            || role.viewSensitive() && !held.contains(IdentityPermissions.SENSITIVE_VIEW)
            || !role.permissions().stream().map(RolePermission::authority).allMatch(held::contains);
    if (exceeds) {
      throw new BusinessException(
          IdentityErrorCode.PRIVILEGE_ESCALATION, "You cannot grant more than you hold");
    }
  }

  /** True when the caller is the system administrator. */
  static boolean callerIsSystemAdmin() {
    return callerAuthorities().contains(SYSTEM_ADMIN);
  }

  private static Set<String> callerAuthorities() {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    if (auth == null) {
      return Set.of();
    }
    return auth.getAuthorities().stream()
        .map(GrantedAuthority::getAuthority)
        .collect(Collectors.toSet());
  }
}
