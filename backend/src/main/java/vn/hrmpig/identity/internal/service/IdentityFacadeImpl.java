package vn.hrmpig.identity.internal.service;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.CurrentAccess;
import vn.hrmpig.identity.Feature;
import vn.hrmpig.identity.IdentityFacade;
import vn.hrmpig.identity.internal.entity.Account;
import vn.hrmpig.identity.internal.entity.AccountStatus;
import vn.hrmpig.identity.internal.entity.Role;
import vn.hrmpig.identity.internal.entity.RoleAssignment;
import vn.hrmpig.identity.internal.entity.RoleScope;
import vn.hrmpig.identity.internal.entity.RoleTemplate;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.identity.internal.repository.RoleAssignmentRepository;
import vn.hrmpig.identity.internal.repository.RoleRepository;

/** Public questions of the identity module, answered from the session and the account table. */
@Service
class IdentityFacadeImpl implements IdentityFacade, CurrentAccess {

  private final AccountRepository accounts;
  private final RoleAssignmentRepository assignments;
  private final RoleRepository roles;

  IdentityFacadeImpl(
      AccountRepository accounts, RoleAssignmentRepository assignments, RoleRepository roles) {
    this.accounts = accounts;
    this.assignments = assignments;
    this.roles = roles;
  }

  @Override
  @Transactional(readOnly = true)
  public Set<UUID> companyApprovers(UUID companyId) {
    return Set.copyOf(
        assignments.findAccountIdsGranting(
            companyId,
            Feature.REQUESTS,
            Action.APPROVE,
            List.of(RoleScope.COMPANY, RoleScope.GROUP),
            AccountStatus.ACTIVE));
  }

  @Override
  @Transactional(readOnly = true)
  public List<String> companyDocumentHrEmails(UUID companyId) {
    return companyEmails(companyId, Feature.DOCUMENTS, Action.VIEW);
  }

  @Override
  @Transactional(readOnly = true)
  public List<String> companyEmployeeHrEmails(UUID companyId) {
    return companyEmails(companyId, Feature.EMPLOYEES, Action.UPDATE);
  }

  @Override
  @Transactional(readOnly = true)
  public List<String> companyAdvanceHrEmails(UUID companyId) {
    return companyEmails(companyId, Feature.ADVANCES, Action.UPDATE);
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<String> emailByAccountId(UUID accountId) {
    return accountId == null
        ? Optional.empty()
        : accounts.findById(accountId).map(Account::getEmail);
  }

  @Override
  @Transactional(readOnly = true)
  public Map<UUID, String> emailsByAccountIds(Collection<UUID> accountIds) {
    if (accountIds == null || accountIds.isEmpty()) {
      return Map.of();
    }
    return accounts.findAllById(Set.copyOf(accountIds)).stream()
        .filter(a -> a.getStatus() == AccountStatus.ACTIVE)
        .collect(Collectors.toUnmodifiableMap(Account::getId, Account::getEmail));
  }

  private List<String> companyEmails(UUID companyId, Feature feature, Action action) {
    Set<UUID> ids =
        assignments.findAccountIdsGranting(
            companyId,
            feature,
            action,
            List.of(RoleScope.COMPANY, RoleScope.GROUP),
            AccountStatus.ACTIVE);
    if (ids.isEmpty()) {
      return List.of();
    }
    return accounts.findAllById(ids).stream().map(Account::getEmail).distinct().sorted().toList();
  }

  @Override
  @Transactional(readOnly = true)
  public Set<UUID> callerRoleIds(UUID accountId, UUID companyId) {
    return assignments.findByAccountIdAndCompanyId(accountId, companyId).stream()
        .map(RoleAssignment::getRoleId)
        .collect(Collectors.toUnmodifiableSet());
  }

  @Override
  @Transactional(readOnly = true)
  public boolean roleExistsInCompany(UUID companyId, UUID roleId) {
    return roles.findById(roleId).map(r -> companyId.equals(r.getCompanyId())).orElse(false);
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<UUID> companyHrRoleId(UUID companyId) {
    return roles.findByCompanyIdAndTemplateCode(companyId, RoleTemplate.HR).map(Role::getId);
  }

  @Override
  @Transactional(readOnly = true)
  public List<RoleOption> companyRoles(UUID companyId) {
    return roles.findByCompanyIdOrderByNameAsc(companyId).stream()
        .map(r ->
            new RoleOption(
                r.getId(),
                r.getName(),
                r.getTemplateCode() == null ? null : r.getTemplateCode().name()))
        .toList();
  }

  @Override
  @Transactional(readOnly = true)
  public Map<UUID, String> roleNamesByIds(Collection<UUID> roleIds) {
    if (roleIds == null || roleIds.isEmpty()) {
      return Map.of();
    }
    return roles.findAllById(Set.copyOf(roleIds)).stream()
        .collect(Collectors.toUnmodifiableMap(Role::getId, Role::getName));
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<UUID> accountIdByEmail(String email) {
    return email == null
        ? Optional.empty()
        : accounts.findByEmailIgnoreCase(email.strip()).map(Account::getId);
  }

  @Override
  public Optional<CallerAccess> get() {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    if (auth == null
        || !(auth.getPrincipal() instanceof AuthenticatedAccount account)
        || !(auth.getDetails() instanceof AccountAccess access)) {
      return Optional.empty();
    }
    return Optional.of(
        new CallerAccess(
            account.id(),
            account.email(),
            account.systemAdmin() || access.systemAdmin(),
            access.companyAuthorities(),
            access.groupAuthorities(),
            access.scope()));
  }

  @Override
  @Transactional
  public void scheduleDeactivation(UUID accountId, LocalDate lastDay) {
    accounts.findById(accountId).ifPresent(a -> a.scheduleDeactivation(lastDay));
  }
}
