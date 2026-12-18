package vn.hrmpig.identity.internal.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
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
   * Called by the mailer in a short transaction before SMTP; if SMTP fails, the mailer revokes only
   * this token's hash via {@link #revokeTokenHash(String)}.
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

  /**
   * Revokes only the specific unused token matching {@code tokenHash}, so an overlapping resend
   * that already succeeded with a newer token is never invalidated.
   */
  void revokeTokenHash(String tokenHash) {
    Instant now = clock.instant();
    tokens.findByTokenHash(tokenHash).filter(t -> t.isUsable(now)).ifPresent(t -> t.use(now));
  }

  private void revoke(Account account) {
    tokens
        .findByAccountIdAndPurposeAndUsedAtIsNull(account.getId(), OneTimeToken.INVITE)
        .forEach(t -> t.use(clock.instant()));
  }
}
