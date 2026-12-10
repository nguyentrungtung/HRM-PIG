package vn.hrmpig.shared.internal.config;

import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.modulith.events.IncompleteEventPublications;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Outbox (ADR-0005): events whose listener failed (SMTP down…) stay in {@code event_publication};
 * besides the resubmission on restart, they are resubmitted here every few minutes.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
class OutboxRetryConfig {

  private final IncompleteEventPublications incomplete;
  private final Duration minAge;

  OutboxRetryConfig(
      IncompleteEventPublications incomplete,
      @Value("${app.outbox.retry-min-age:PT1M}") Duration minAge) {
    this.incomplete = incomplete;
    this.minAge = minAge;
  }

  /** Resubmits publications still incomplete after {@code app.outbox.retry-min-age}. */
  @Scheduled(
      initialDelayString = "${app.outbox.retry-interval:PT5M}",
      fixedDelayString = "${app.outbox.retry-interval:PT5M}")
  void resubmit() {
    incomplete.resubmitIncompletePublicationsOlderThan(minAge);
  }
}
