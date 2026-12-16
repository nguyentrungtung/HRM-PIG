package vn.hrmpig.identity.internal.service;

import java.util.List;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import vn.hrmpig.audit.AuditAction;
import vn.hrmpig.audit.AuditEntry;
import vn.hrmpig.audit.AuditFacade;
import vn.hrmpig.identity.internal.entity.RoleAssignment;

/** Shared SEC-09 audit helpers for identity services. */
final class IdentityAudit {

  private static final AuditEntry.Actor SYSTEM = new AuditEntry.Actor(null, "system");

  private IdentityAudit() {}

  static AuditEntry.Actor actor() {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    if (auth != null && auth.getPrincipal() instanceof AuthenticatedAccount account) {
      return new AuditEntry.Actor(account.id(), account.email());
    }
    return SYSTEM;
  }

  static void recordRole(
      AuditFacade audit, UUID companyId, AuditAction action, UUID roleId, List<String> fields) {
    audit.record(new AuditEntry(companyId, actor(), action, "ROLE", roleId, fields));
  }

  static void recordAccount(
      AuditFacade audit, UUID companyId, AuditAction action, UUID accountId, List<String> fields) {
    audit.record(new AuditEntry(companyId, actor(), action, "ACCOUNT", accountId, fields));
  }

  static UUID singleCompanyOrNull(List<RoleAssignment> held) {
    List<UUID> companies = held.stream().map(RoleAssignment::getCompanyId).distinct().toList();
    return companies.size() == 1 ? companies.getFirst() : null;
  }
}
