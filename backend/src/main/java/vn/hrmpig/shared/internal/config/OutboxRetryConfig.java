package vn.hrmpig.shared.internal.config;

import java.time.Duration;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.modulith.events.FailedEventPublications;
import org.springframework.modulith.events.ResubmissionOptions;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Outbox (ADR-0005): events whose listener failed (SMTP down…) stay in {@code event_publication};
 * besides the resubmission on restart, they are resubmitted here every few minutes.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
class OutboxRetryConfig {

  private final FailedEventPublications failed;
  private final Duration minAge;
  private final int maxAttempts;

  OutboxRetryConfig(
      FailedEventPublications failed,
      @Value("${app.outbox.retry-min-age:PT1M}") Duration minAge,
      @Value("${app.outbox.max-attempts:24}") int maxAttempts) {
    this.failed = failed;
    this.minAge = minAge;
    this.maxAttempts = maxAttempts;
  }

  /**
   * Resubmits publications whose listener failed, once older than {@code app.outbox.retry-min-age},
   * at most {@code app.outbox.max-attempts} times (24 × 5 minutes ≈ 2 hours); after that only a
   * restart or a new invitation sends again.
   */
  @Scheduled(
      initialDelayString = "${app.outbox.retry-interval:PT5M}",
      fixedDelayString = "${app.outbox.retry-interval:PT5M}")
  @SchedulerLock(name = "shared:outbox-retry", lockAtMostFor = "PT4M", lockAtLeastFor = "PT10S")
  public void resubmit() {
    failed.resubmit(
        ResubmissionOptions.defaults()
            .withMinAge(minAge)
            .withFilter(p -> p.getCompletionAttempts() < maxAttempts));
  }
}
