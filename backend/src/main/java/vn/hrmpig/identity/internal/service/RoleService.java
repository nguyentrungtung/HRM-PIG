package vn.hrmpig.identity.internal.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.audit.AuditAction;
import vn.hrmpig.audit.AuditFacade;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.Feature;
import vn.hrmpig.identity.internal.dto.PermissionDto;
import vn.hrmpig.identity.internal.dto.RoleRequest;
import vn.hrmpig.identity.internal.dto.RoleResponse;
import vn.hrmpig.identity.internal.entity.Role;
import vn.hrmpig.identity.internal.entity.RoleDefinition;
import vn.hrmpig.identity.internal.entity.RolePermission;
import vn.hrmpig.identity.internal.repository.RoleAssignmentRepository;
import vn.hrmpig.identity.internal.repository.RoleRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;
import vn.hrmpig.shared.StaleEdits;

/** Roles of the companies the caller sees (US-08). */
@Service
public class RoleService {

  private static final UUID NO_ID = new UUID(0L, 0L);
  private static final Comparator<PermissionDto> BY_FEATURE_ACTION =
      Comparator.comparing(PermissionDto::feature).thenComparing(PermissionDto::action);

  private final RoleRepository roles;
  private final RoleAssignmentRepository assignments;
  private final OrganizationFacade organization;
  private final ApplicationEventPublisher events;
  private final AuditFacade audit;

  /** Wires repositories, the organization module, events and the audit log. */
  public RoleService(
      RoleRepository roles,
      RoleAssignmentRepository assignments,
      OrganizationFacade organization,
      ApplicationEventPublisher events,
      AuditFacade audit) {
    this.roles = roles;
    this.assignments = assignments;
    this.organization = organization;
    this.events = events;
    this.audit = audit;
  }

  /** Roles of a visible company by name; 404 for an unknown or invisible company. */
  @Transactional(readOnly = true)
  public List<RoleResponse> list(UUID companyId) {
    requireCompany(companyId);
    RoleGuard.checkManages(companyId, Action.VIEW);
    return roles.findByCompanyIdOrderByNameAsc(companyId).stream()
        .map(RoleService::toResponse)
        .toList();
  }

  /** Creates a role (AC1); refuses duplicates and privilege escalation (AC7). */
  @Transactional
  public RoleResponse create(UUID companyId, RoleRequest request) {
    requireCompany(companyId);
    RoleGuard.checkManages(companyId, Action.CREATE);
    RoleDefinition definition = definition(request);
    RoleGuard.checkGrantable(companyId, definition, null);
    checkUnique(companyId, definition.name(), NO_ID);
    Role saved = roles.save(new Role(organization.groupId(), companyId, definition));
    IdentityAudit.recordRole(
        audit,
        companyId,
        AuditAction.CREATE,
        saved.getId(),
        List.of("name", "scope", "viewSensitive", "permissions"));
    return toResponse(saved);
  }

  /** Updates a role with the version the editor saw (TASK-049). */
  @Transactional
  public RoleResponse update(UUID id, RoleRequest request) {
    Role role = load(id);
    StaleEdits.check(request.version(), role.getVersion());
    RoleDefinition definition = definition(request);
    UUID companyId = role.getCompanyId();
    RoleGuard.checkManages(companyId, Action.UPDATE);
    RoleGuard.checkGrantable(companyId, role.definition(), null);
    RoleGuard.checkGrantable(companyId, definition, null);
    UUID caller = RoleGuard.callerId();
    if (!RoleGuard.callerIsSystemAdmin()
        && caller != null
        && assignments.existsByAccountIdAndRoleId(caller, id)) {
      throw new BusinessException(
          IdentityErrorCode.PRIVILEGE_ESCALATION, "You cannot change a role you hold");
    }
    checkPrivacySeparation(id, definition);
    if (definition.scope() != role.getScope() && assignments.existsByRoleId(id)) {
      // holders were assigned for the old scope (a UNIT role carries a unit, others do not)
      throw new BusinessException(
          IdentityErrorCode.ROLE_IN_USE,
          "The scope of an assigned role cannot change",
          Map.of("accounts", assignments.findAccountEmailsByRoleId(id)));
    }
    checkUnique(role.getCompanyId(), definition.name(), id);
    List<String> changed = changedFields(role.definition(), definition);
    role.apply(definition);
    RoleResponse saved = toResponse(roles.saveAndFlush(role));
    if (!changed.isEmpty()) {
      IdentityAudit.recordRole(audit, companyId, AuditAction.UPDATE, role.getId(), changed);
    }
    events.publishEvent(new AccessChanged());
    return saved;
  }

  /** Deletes an unused role; a role still held is refused with the holders' e-mails (AC3). */
  @Transactional
  public void delete(UUID id) {
    Role role = load(id);
    RoleGuard.checkManages(role.getCompanyId(), Action.DELETE);
    RoleGuard.checkGrantable(role.getCompanyId(), role.definition(), null);
    List<String> holders = assignments.findAccountEmailsByRoleId(id);
    if (!holders.isEmpty()) {
      throw new BusinessException(
          IdentityErrorCode.ROLE_IN_USE,
          "The role is assigned to " + holders.size() + " account(s)",
          Map.of("accounts", holders));
    }
    UUID companyId = role.getCompanyId();
    UUID roleId = role.getId();
    roles.delete(role);
    IdentityAudit.recordRole(audit, companyId, AuditAction.DELETE, roleId, List.of("name"));
  }

  private static List<String> changedFields(RoleDefinition before, RoleDefinition after) {
    List<String> changed = new ArrayList<>();
    if (!Objects.equals(before.name(), after.name())) {
      changed.add("name");
    }
    if (before.scope() != after.scope()) {
      changed.add("scope");
    }
    if (before.viewSensitive() != after.viewSensitive()) {
      changed.add("viewSensitive");
    }
    if (!Objects.equals(before.permissions(), after.permissions())) {
      changed.add("permissions");
    }
    return List.copyOf(changed);
  }

  private Role load(UUID id) {
    return roles
        .findById(id)
        .orElseThrow(() -> new BusinessException(CommonErrorCode.NOT_FOUND, "Role not found"));
  }

  private void requireCompany(UUID companyId) {
    if (!organization.companyVisible(companyId)) {
      throw new BusinessException(CommonErrorCode.NOT_FOUND, "Company not found");
    }
  }

  private void checkPrivacySeparation(UUID roleId, RoleDefinition definition) {
    boolean grantsPrivacy =
        definition.permissions().stream().anyMatch(p -> p.feature() == Feature.PRIVACY);
    if (grantsPrivacy && assignments.existsSystemAdminHolder(roleId)) {
      throw new BusinessException(
          IdentityErrorCode.PRIVILEGE_ESCALATION,
          "Cannot grant privacy permission to a role held by system administrator");
    }
  }

  private void checkUnique(UUID companyId, String name, UUID exceptId) {
    if (roles.existsByCompanyIdAndNameIgnoreCaseAndIdNot(companyId, name, exceptId)) {
      throw new BusinessException(IdentityErrorCode.ROLE_NAME_EXISTS, "Role name already exists");
    }
  }

  private static RoleDefinition definition(RoleRequest request) {
    Set<RolePermission> permissions =
        request.permissions().stream()
            .map(p -> new RolePermission(p.feature(), p.action()))
            .collect(Collectors.toSet());
    return new RoleDefinition(
        request.name().strip(), request.scope(), request.viewSensitive(), permissions);
  }

  static RoleResponse toResponse(Role role) {
    List<PermissionDto> permissions =
        role.getPermissions().stream()
            .map(p -> new PermissionDto(p.feature(), p.action()))
            .sorted(BY_FEATURE_ACTION)
            .toList();
    return new RoleResponse(
        role.getId(),
        role.getCompanyId(),
        role.getName(),
        role.getScope(),
        role.isViewSensitive(),
        role.getTemplateCode(),
        permissions,
        role.getVersion());
  }
}
