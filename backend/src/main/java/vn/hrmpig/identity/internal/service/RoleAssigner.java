package vn.hrmpig.identity.internal.service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import vn.hrmpig.audit.AuditAction;
import vn.hrmpig.audit.AuditFacade;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.Feature;
import vn.hrmpig.identity.internal.dto.AssignmentDto;
import vn.hrmpig.identity.internal.entity.Account;
import vn.hrmpig.identity.internal.entity.Role;
import vn.hrmpig.identity.internal.entity.RoleAssignment;
import vn.hrmpig.identity.internal.entity.RoleScope;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.identity.internal.repository.RoleAssignmentRepository;
import vn.hrmpig.identity.internal.repository.RoleRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;

/** Validates and stores role assignments: grantable roles, unit-scoped roles need a unit. */
@Component
class RoleAssigner {

  private final RoleRepository roles;
  private final RoleAssignmentRepository assignments;
  private final AccountRepository accounts;
  private final OrganizationFacade organization;
  private final AccessService access;
  private final AuditFacade audit;

  RoleAssigner(
      RoleRepository roles,
      RoleAssignmentRepository assignments,
      AccountRepository accounts,
      OrganizationFacade organization,
      AccessService access,
      AuditFacade audit) {
    this.roles = roles;
    this.assignments = assignments;
    this.accounts = accounts;
    this.organization = organization;
    this.access = access;
    this.audit = audit;
  }

  /**
   * Refuses (403) unless the caller may change this account: everything it holds, in every company
   * — also those the caller does not see — lies within the caller's rights and scope there.
   */
  void checkCovers(UUID accountId, Action action) {
    if (!RoleGuard.callerIsSystemAdmin()) {
      RoleGuard.checkCovers(access.load(accountId), action);
    }
  }

  /**
   * Gives the account the requested roles; refuses roles the caller could not grant in their
   * company ({@code USERS:action} there, within the caller's rights and units).
   */
  List<RoleAssignment> assign(UUID accountId, List<AssignmentDto> requested, Action action) {
    UUID groupId = organization.groupId();
    boolean targetSystemAdmin =
        accounts.findById(accountId).map(Account::isSystemAdmin).orElse(false);
    Set<UUID> seenCompanies = new HashSet<>();
    List<RoleAssignment> created = new ArrayList<>();
    for (AssignmentDto wanted : Set.copyOf(requested)) {
      Role role =
          roles
              .findById(wanted.roleId())
              .orElseThrow(() -> invalid("Role not found in a visible company"));
      checkPrivacySeparation(targetSystemAdmin, role);
      if (!seenCompanies.add(role.getCompanyId())) {
        throw invalid("At most one role per company");
      }
      UUID unitId = role.getScope() == RoleScope.UNIT ? wanted.unitId() : null;
      RoleGuard.checkManages(role.getCompanyId(), action);
      if (role.getScope() == RoleScope.UNIT && !unitOf(unitId, role.getCompanyId())) {
        throw invalid("A unit-scoped role needs a unit of its company");
      }
      RoleGuard.checkGrantable(role.getCompanyId(), role.definition(), unitId);
      created.add(
          new RoleAssignment(groupId, role.getCompanyId(), accountId, role.getId(), unitId));
    }
    List<RoleAssignment> saved = assignments.saveAll(created);
    recordAssignmentAudit(accountId, saved, action);
    return saved;
  }

  private void recordAssignmentAudit(UUID accountId, List<RoleAssignment> saved, Action action) {
    AuditAction auditAction = action == Action.CREATE ? AuditAction.CREATE : AuditAction.UPDATE;
    for (RoleAssignment assignment : saved) {
      List<String> fields =
          assignment.getUnitId() == null ? List.of("roleId") : List.of("roleId", "unitId");
      IdentityAudit.recordAccount(audit, assignment.getCompanyId(), auditAction, accountId, fields);
    }
  }

  /** Refuses (422) a role that is not a visible role of {@code companyId}. */
  void checkRoleOf(UUID roleId, UUID companyId) {
    roles
        .findById(roleId)
        .filter(role -> role.getCompanyId().equals(companyId))
        .orElseThrow(() -> invalid("The role belongs to another company"));
  }

  /** The visible roles behind the assignments, by id. */
  Map<UUID, Role> rolesById(List<RoleAssignment> held) {
    return roles.findAllById(held.stream().map(RoleAssignment::getRoleId).toList()).stream()
        .collect(Collectors.toMap(Role::getId, Function.identity()));
  }

  private boolean unitOf(UUID unitId, UUID companyId) {
    return unitId != null
        && organization.unitCompanyId(unitId).map(companyId::equals).orElse(false);
  }

  private static void checkPrivacySeparation(boolean targetSystemAdmin, Role role) {
    if (targetSystemAdmin
        && role.getPermissions().stream().anyMatch(p -> p.feature() == Feature.PRIVACY)) {
      throw new BusinessException(
          IdentityErrorCode.PRIVILEGE_ESCALATION,
          "System administrator cannot hold privacy re-identification permission");
    }
  }

  private static BusinessException invalid(String detail) {
    return new BusinessException(IdentityErrorCode.INVALID_ASSIGNMENT, detail);
  }
}
