package vn.hrmpig.identity.internal.service;

import java.util.Optional;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.CurrentAccess;
import vn.hrmpig.identity.IdentityFacade;
import vn.hrmpig.identity.internal.entity.Account;
import vn.hrmpig.identity.internal.repository.AccountRepository;

/** Public questions of the identity module, answered from the session and the account table. */
@Service
class IdentityFacadeImpl implements IdentityFacade, CurrentAccess {

  private final AccountRepository accounts;

  IdentityFacadeImpl(AccountRepository accounts) {
    this.accounts = accounts;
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
