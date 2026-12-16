package vn.hrmpig.identity.internal.service;

import java.time.Clock;
import java.time.Instant;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.identity.internal.entity.Account;
import vn.hrmpig.identity.internal.entity.AccountStatus;
import vn.hrmpig.identity.internal.entity.OneTimeToken;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.identity.internal.repository.OneTimeTokenRepository;
import vn.hrmpig.shared.BusinessException;

/** Accepts an invitation: one use, 72 hours, one error for every bad link (ADR-0013). */
@Service
public class ActivationService {

  private final OneTimeTokenRepository tokens;
  private final AccountRepository accounts;
  private final PasswordEncoder passwordEncoder;
  private final ApplicationEventPublisher events;
  private final Clock clock;
  private final PasswordPolicy policy;

  /** Wires repositories, the password encoder, events, the clock and the password policy. */
  public ActivationService(
      OneTimeTokenRepository tokens,
      AccountRepository accounts,
      PasswordEncoder passwordEncoder,
      ApplicationEventPublisher events,
      Clock clock,
      PasswordPolicy policy) {
    this.tokens = tokens;
    this.accounts = accounts;
    this.passwordEncoder = passwordEncoder;
    this.events = events;
    this.clock = clock;
    this.policy = policy;
  }

  /** Sets the password and activates the account; 400 IDENTITY_TOKEN_INVALID otherwise. */
  @Transactional
  public void activate(String rawToken, String password) {
    Instant now = clock.instant();
    OneTimeToken token =
        tokens
            .findByTokenHash(OneTimeTokens.hash(rawToken))
            .filter(t -> OneTimeToken.INVITE.equals(t.getPurpose()) && t.isUsable(now))
            .orElseThrow(ActivationService::invalid);
    Account account =
        accounts
            .findById(token.getAccountId())
            .filter(a -> a.getStatus() == AccountStatus.PENDING)
            .orElseThrow(ActivationService::invalid);
    if (account.hasLeft(Dates.today(clock))) {
      throw new BusinessException(IdentityErrorCode.ACCOUNT_DEACTIVATED);
    }
    policy.check(password); // BR-39: no common password (TASK-023 AC10)
    token.use(now);
    account.activate(passwordEncoder.encode(password));
    events.publishEvent(new AccessChanged());
  }

  private static BusinessException invalid() {
    return new BusinessException(IdentityErrorCode.TOKEN_INVALID, "Invalid or expired link");
  }
}
