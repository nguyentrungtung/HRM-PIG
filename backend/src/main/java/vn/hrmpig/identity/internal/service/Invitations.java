package vn.hrmpig.identity.internal.service;

import java.time.Clock;
import java.time.Duration;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import vn.hrmpig.identity.internal.entity.Account;
import vn.hrmpig.identity.internal.entity.OneTimeToken;
import vn.hrmpig.identity.internal.repository.OneTimeTokenRepository;

/** Activation links (ADR-0013): tokens are stored hashed, 72 hours, single use. */
@Component
class Invitations {

  /** ADR-0013: invitation links live 72 hours. */
  static final Duration TTL = Duration.ofHours(72);

  private final OneTimeTokenRepository tokens;
  private final ApplicationEventPublisher events;
  private final Clock clock;

  Invitations(OneTimeTokenRepository tokens, ApplicationEventPublisher events, Clock clock) {
    this.tokens = tokens;
    this.events = events;
    this.clock = clock;
  }

  /** Revokes the account's earlier links at once and queues the e-mail with a new one. */
  void send(Account account) {
    revoke(account);
    events.publishEvent(new AccountInvited(account.getId()));
  }

  /**
   * Revokes earlier links and stores a new one (hash only); returns the raw token for the e-mail.
   * Called by the mailer inside its transaction: a failed e-mail rolls the new token back.
   */
  String issue(Account account) {
    revoke(account);
    String token = OneTimeTokens.newToken();
    tokens.save(
        new OneTimeToken(
            account.getId(),
            OneTimeToken.INVITE,
            OneTimeTokens.hash(token),
            clock.instant().plus(TTL)));
    return token;
  }

  /** Revokes all unused invitation tokens of {@code accountId} (used on SMTP failure cleanup). */
  void revokeByAccountId(UUID accountId) {
    tokens
        .findByAccountIdAndPurposeAndUsedAtIsNull(accountId, OneTimeToken.INVITE)
        .forEach(t -> t.use(clock.instant()));
  }

  private void revoke(Account account) {
    revokeByAccountId(account.getId());
  }
}
