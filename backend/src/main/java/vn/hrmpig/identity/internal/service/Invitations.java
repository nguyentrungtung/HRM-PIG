package vn.hrmpig.identity.internal.service;

import java.time.Clock;
import java.time.Duration;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import vn.hrmpig.identity.internal.entity.Account;
import vn.hrmpig.identity.internal.entity.OneTimeToken;
import vn.hrmpig.identity.internal.repository.OneTimeTokenRepository;

/** Issues activation links (ADR-0013); the e-mail itself leaves through the outbox. */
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

  /** Revokes earlier links of the account, stores a new one and queues its e-mail. */
  void send(Account account) {
    tokens
        .findByAccountIdAndPurposeAndUsedAtIsNull(account.getId(), OneTimeToken.INVITE)
        .forEach(t -> t.use(clock.instant()));
    String token = OneTimeTokens.newToken();
    tokens.save(
        new OneTimeToken(
            account.getId(),
            OneTimeToken.INVITE,
            OneTimeTokens.hash(token),
            clock.instant().plus(TTL)));
    events.publishEvent(new AccountInvited(account.getId(), account.getEmail(), token));
  }
}
