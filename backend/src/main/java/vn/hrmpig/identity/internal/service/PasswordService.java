package vn.hrmpig.identity.internal.service;

import java.time.Clock;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.identity.internal.entity.Account;
import vn.hrmpig.identity.internal.entity.AccountStatus;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.shared.BusinessException;

/** The signed-in owner changes their password (US-49 AC1, AC2, BR-39). */
@Service
public class PasswordService {

  private static final Logger log = LoggerFactory.getLogger(PasswordService.class);

  private final AccountRepository accounts;
  private final PasswordEncoder passwordEncoder;
  private final PasswordPolicy policy;
  private final ApplicationEventPublisher events;
  private final Clock clock;

  /** Wires the repository, encoder, policy, event publisher and clock. */
  public PasswordService(
      AccountRepository accounts,
      PasswordEncoder passwordEncoder,
      PasswordPolicy policy,
      ApplicationEventPublisher events,
      Clock clock) {
    this.accounts = accounts;
    this.passwordEncoder = passwordEncoder;
    this.policy = policy;
    this.events = events;
    this.clock = clock;
  }

  /**
   * Checks the current password (a wrong one counts towards the temporary lock like a failed
   * login), then the policy, then stores the new hash. Ending the other sessions is the caller's
   * job.
   */
  @Transactional(noRollbackFor = BusinessException.class)
  public void change(UUID accountId, String currentPassword, String newPassword) {
    Account account =
        accounts
            .findById(accountId)
            .filter(a -> a.getStatus() == AccountStatus.ACTIVE)
            .orElseThrow(() -> new BusinessException(IdentityErrorCode.WRONG_PASSWORD));
    if (account.isLocked(clock.instant())) {
      throw new BusinessException(IdentityErrorCode.ACCOUNT_LOCKED);
    }
    if (currentPassword == null
        || !passwordEncoder.matches(currentPassword, account.getPasswordHash())) {
      account.recordFailure(clock.instant());
      throw new BusinessException(IdentityErrorCode.WRONG_PASSWORD);
    }
    policy.check(newPassword);
    if (passwordEncoder.matches(newPassword, account.getPasswordHash())) {
      throw PasswordPolicy.weak("SAME_AS_CURRENT");
    }
    account.changePassword(passwordEncoder.encode(newPassword));
    events.publishEvent(new PasswordChanged(accountId, clock.instant()));
    log.info("account {} changed its password", accountId);
  }
}
