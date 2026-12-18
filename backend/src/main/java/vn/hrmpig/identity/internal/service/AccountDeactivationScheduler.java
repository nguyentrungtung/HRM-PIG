package vn.hrmpig.identity.internal.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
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
  private final TransactionTemplate transaction;
  private final Clock clock;

  AccountDeactivationScheduler(
      AccountRepository accounts,
      AccountSessions sessions,
      ApplicationEventPublisher events,
      PlatformTransactionManager transactionManager,
      Clock clock) {
    this.accounts = accounts;
    this.sessions = sessions;
    this.events = events;
    // explicit transaction: scheduledRun() calls applyDue() on this, past any @Transactional proxy
    this.transaction = new TransactionTemplate(transactionManager);
    this.clock = clock;
  }

  /** Daily run (default 00:05 Vietnam time) under ShedLock. */
  @Scheduled(cron = "${app.identity.deactivation-cron:0 5 0 * * *}", zone = Dates.ZONE)
  @SchedulerLock(
      name = "identity:account-deactivation",
      lockAtMostFor = "PT10M",
      lockAtLeastFor = "PT10S")
  public void scheduledRun() {
    applyDue(Dates.today(clock));
  }

  /**
   * Locks every active account whose last day of use is before {@code today}.
   *
   * @param today the current day (Vietnam time)
   * @return number of accounts locked
   */
  public int applyDue(LocalDate today) {
    Integer locked = transaction.execute(status -> lock(today));
    int count = locked == null ? 0 : locked;
    if (count > 0) {
      LOG.info("{} account(s) locked for leaving before {}", count, today);
    }
    return count;
  }

  private int lock(LocalDate today) {
    List<Account> due = accounts.findDueForDeactivation(today);
    for (Account account : due) {
      account.deactivateForLeaving();
      sessions.endAll(account.getId());
    }
    if (!due.isEmpty()) {
      events.publishEvent(new AccessChanged());
    }
    return due.size();
  }
}
