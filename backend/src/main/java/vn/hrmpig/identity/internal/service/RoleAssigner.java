package vn.hrmpig.identity.internal.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import vn.hrmpig.identity.internal.dto.AssignmentDto;
import vn.hrmpig.identity.internal.entity.Role;
import vn.hrmpig.identity.internal.entity.RoleAssignment;
import vn.hrmpig.identity.internal.entity.RoleScope;
import vn.hrmpig.identity.internal.repository.RoleAssignmentRepository;
import vn.hrmpig.identity.internal.repository.RoleRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;

/** Validates and stores role assignments: grantable roles, unit-scoped roles need a unit. */
@Component
class RoleAssigner {

  private final RoleRepository roles;
  private final RoleAssignmentRepository assignments;
  private final OrganizationFacade organization;

  RoleAssigner(
      RoleRepository roles, RoleAssignmentRepository assignments, OrganizationFacade organization) {
    this.roles = roles;
    this.assignments = assignments;
    this.organization = organization;
  }

  /** Gives the account the requested roles; refuses roles the caller could not grant. */
  List<RoleAssignment> assign(UUID accountId, List<AssignmentDto> requested) {
    UUID groupId = organization.groupId();
    List<RoleAssignment> created = new ArrayList<>();
    for (AssignmentDto wanted : Set.copyOf(requested)) {
      Role role =
          roles
              .findById(wanted.roleId())
              .orElseThrow(() -> invalid("Role not found in a visible company"));
      RoleGuard.checkGrantable(role.definition());
      UUID unitId = role.getScope() == RoleScope.UNIT ? wanted.unitId() : null;
      if (role.getScope() == RoleScope.UNIT && !unitOf(unitId, role.getCompanyId())) {
        throw invalid("A unit-scoped role needs a unit of its company");
      }
      created.add(
          new RoleAssignment(groupId, role.getCompanyId(), accountId, role.getId(), unitId));
    }
    return assignments.saveAll(created);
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

  private static BusinessException invalid(String detail) {
    return new BusinessException(IdentityErrorCode.INVALID_ASSIGNMENT, detail);
  }
}
