package vn.hrmpig.identity.internal.service;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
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
import vn.hrmpig.identity.internal.entity.RoleScope;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.identity.internal.repository.RoleAssignmentRepository;

/** Public questions of the identity module, answered from the session and the account table. */
@Service
class IdentityFacadeImpl implements IdentityFacade, CurrentAccess {

  private final AccountRepository accounts;
  private final RoleAssignmentRepository assignments;

  IdentityFacadeImpl(AccountRepository accounts, RoleAssignmentRepository assignments) {
    this.accounts = accounts;
    this.assignments = assignments;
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
    Set<UUID> ids =
        assignments.findAccountIdsGranting(
            companyId,
            Feature.DOCUMENTS,
            Action.VIEW,
            List.of(RoleScope.COMPANY, RoleScope.GROUP),
            AccountStatus.ACTIVE);
    if (ids.isEmpty()) {
      return List.of();
    }
    return accounts.findAllById(ids).stream().map(Account::getEmail).distinct().sorted().toList();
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
            access.scope()));
  }
}
