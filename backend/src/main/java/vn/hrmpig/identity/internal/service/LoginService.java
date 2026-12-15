package vn.hrmpig.identity.internal.service;

import java.time.Clock;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.identity.internal.entity.Account;
import vn.hrmpig.identity.internal.entity.AccountStatus;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;

/** Checks e-mail + password and applies the temporary lock (AC2, AC3). */
@Service
public class LoginService {

  private final AccountRepository accounts;
  private final PasswordEncoder passwordEncoder;
  private final Clock clock;
  private final OrganizationFacade organization;
  private final String dummyHash;

  /** Wires dependencies and prepares the dummy hash used for unknown e-mails. */
  public LoginService(
      AccountRepository accounts,
      PasswordEncoder passwordEncoder,
      Clock clock,
      OrganizationFacade organization) {
    this.accounts = accounts;
    this.passwordEncoder = passwordEncoder;
    this.clock = clock;
    this.organization = organization;
    this.dummyHash = passwordEncoder.encode(UUID.randomUUID().toString());
  }

  /**
   * Returns the account when the password matches; otherwise throws a {@link BusinessException}
   * that does not reveal whether the e-mail exists. An account locked because its employee left
   * says so, but only when the password is right (TASK-023 AC7).
   */
  @Transactional(noRollbackFor = BusinessException.class)
  public AuthenticatedAccount login(String email, String rawPassword) {
    Account account = accounts.findForLogin(email.strip()).orElse(null);
    boolean left = account != null && account.hasLeft(Dates.today(clock));
    if (account == null || (account.getStatus() != AccountStatus.ACTIVE && !left)) {
      passwordEncoder.matches(rawPassword, dummyHash); // same cost as a real check
      throw new BusinessException(IdentityErrorCode.BAD_CREDENTIALS);
    }
    checkPassword(account, rawPassword);
    if (left) {
      // only a caller who knows the password learns why (TASK-023 Q4)
      throw new BusinessException(IdentityErrorCode.ACCOUNT_DEACTIVATED);
    }
    account.recordSuccess();
    return new AuthenticatedAccount(
        account.getId(), account.getEmail(), organization.groupId(), account.isSystemAdmin());
  }

  /**
   * 401 while the temporary lock lasts or when the password is wrong (counted towards the lock).
   */
  private void checkPassword(Account account, String rawPassword) {
    if (account.isLocked(clock.instant())) {
      throw new BusinessException(IdentityErrorCode.ACCOUNT_LOCKED);
    }
    if (!passwordEncoder.matches(rawPassword, account.getPasswordHash())) {
      account.recordFailure(clock.instant());
      throw new BusinessException(IdentityErrorCode.BAD_CREDENTIALS);
    }
  }
}
