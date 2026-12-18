package vn.hrmpig.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

/**
 * Deterministic helpers for Spring Modulith outbox retry integration tests: avoids concurrent
 * Mockito re-stubbing and waits until {@code event_publication.status = 'FAILED'} before calling
 * {@code FailedEventPublications.resubmit}.
 */
public final class OutboxTestSupport {

  private OutboxTestSupport() {}

  /**
   * Stubs {@code mail.send} once with a thread-safe failure switch and captures messages sent after
   * recovery without re-stubbing Mockito while background listeners run.
   */
  public static MailSwitch stubFailUntilRecovered(JavaMailSender mail, String errorMessage) {
    AtomicBoolean failing = new AtomicBoolean(true);
    List<SimpleMailMessage> delivered = new CopyOnWriteArrayList<>();
    doAnswer(
            inv -> {
              if (failing.get()) {
                throw new MailSendException(errorMessage);
              }
              delivered.add(inv.getArgument(0));
              return null;
            })
        .when(mail)
        .send(any(SimpleMailMessage.class));
    return new MailSwitch(failing, delivered);
  }

  /**
   * Waits until at least one {@code event_publication} matching {@code token} is {@code FAILED}.
   */
  public static void awaitFailedPublication(JdbcTemplate owner, String serializedToken) {
    awaitFailedPublications(owner, serializedToken, 1);
  }

  /**
   * Waits until at least {@code expectedCount} {@code event_publication} rows matching {@code
   * serializedToken} have reached {@code status = 'FAILED'}.
   */
  public static void awaitFailedPublications(
      JdbcTemplate owner, String serializedToken, int expectedCount) {
    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> {
          Integer failedCount =
              owner.queryForObject(
                  "select count(*) from event_publication"
                      + " where status = 'FAILED' and serialized_event like ?",
                  Integer.class,
                  "%" + serializedToken + "%");
          assertThat(failedCount).isNotNull().isGreaterThanOrEqualTo(expectedCount);
        });
  }

  /** Thread-safe switch controlling the stubbed mail sender and recording recovered deliveries. */
  public static final class MailSwitch {

    private final AtomicBoolean failing;
    private final List<SimpleMailMessage> delivered;

    private MailSwitch(AtomicBoolean failing, List<SimpleMailMessage> delivered) {
      this.failing = failing;
      this.delivered = delivered;
    }

    /** Switches the stubbed mail sender to succeed without mutating Mockito stub state. */
    public void recover() {
      failing.set(false);
    }

    /** Returns a snapshot of messages delivered after {@link #recover()}. */
    public List<SimpleMailMessage> delivered() {
      return List.copyOf(delivered);
    }
  }
}
