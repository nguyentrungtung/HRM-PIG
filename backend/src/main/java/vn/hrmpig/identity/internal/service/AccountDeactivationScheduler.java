package vn.hrmpig.identity.internal.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.identity.internal.entity.Account;
import vn.hrmpig.identity.internal.repository.AccountRepository;

/**
 * Locks the accounts of employees whose last working day is over and ends their sessions (BR-41,
 * TASK-023 Q3); running it twice changes nothing. Until it runs, sign-in and every request already
 * refuse such accounts ({@link Account#isActiveOn}).
 */
@Component
public class AccountDeactivationScheduler {

  private static final Logger LOG = LoggerFactory.getLogger(AccountDeactivationScheduler.class);

  private final AccountRepository accounts;
  private final AccountSessions sessions;
  private final ApplicationEventPublisher events;
  private final Clock clock;

  AccountDeactivationScheduler(
      AccountRepository accounts,
      AccountSessions sessions,
      ApplicationEventPublisher events,
      Clock clock) {
    this.accounts = accounts;
    this.sessions = sessions;
    this.events = events;
    this.clock = clock;
  }

  /** Daily run (default 00:05 Vietnam time). */
  @Scheduled(cron = "${app.identity.deactivation-cron:0 5 0 * * *}", zone = Dates.ZONE)
  public void scheduledRun() {
    applyDue(Dates.today(clock));
  }

  /**
   * Locks every active account whose last day of use is before {@code today}.
   *
   * @param today the current day (Vietnam time)
   * @return number of accounts locked
   */
  @Transactional
  public int applyDue(LocalDate today) {
    List<Account> due = accounts.findDueForDeactivation(today);
    for (Account account : due) {
      account.deactivateForLeaving();
      sessions.endAll(account.getId());
    }
    if (!due.isEmpty()) {
      events.publishEvent(new AccessChanged());
      LOG.info("{} account(s) locked for leaving before {}", due.size(), today);
    }
    return due.size();
  }
}
