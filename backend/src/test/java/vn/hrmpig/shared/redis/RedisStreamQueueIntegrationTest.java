package vn.hrmpig.shared.redis;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import vn.hrmpig.shared.redis.RedisStreamQueue.StreamJob;
import vn.hrmpig.shared.redis.RedisStreamQueue.StreamJobHandler;
import vn.hrmpig.support.IntegrationTestSupport;

/** Verifies Redis Streams delivery, retry backoff, and dead-letter routing (ADR-0005, TC-12). */
@SpringBootTest(
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "management.health.mail.enabled=false"
    })
class RedisStreamQueueIntegrationTest extends IntegrationTestSupport {

  @Autowired private RedisStreamQueue queue;

  @Test
  void deliversEnqueuedJobAndAcknowledges() throws Exception {
    String stream = "test-ok-" + UUID.randomUUID().toString().substring(0, 8);
    CountDownLatch done = new CountDownLatch(1);
    AtomicReference<StreamJob> captured = new AtomicReference<>();

    try (AutoCloseable sub =
        queue.subscribe(
            stream,
            "hrm",
            job -> {
              captured.set(job);
              done.countDown();
            })) {
      String recId = queue.enqueue(stream, "job-1", Map.of("runId", "r-1"));
      assertThat(recId).isNotBlank();
      assertThat(done.await(10, TimeUnit.SECONDS)).isTrue();
      assertThat(captured.get().jobId()).isEqualTo("job-1");
      assertThat(captured.get().attempt()).isEqualTo(1);
      assertThat(captured.get().fields()).containsEntry("runId", "r-1");
    }
  }

  @Test
  void retriesUpToMaxAttemptsThenRoutesToDeadLetterStream() throws Exception {
    String stream = "test-dlq-" + UUID.randomUUID().toString().substring(0, 8);
    long deadBefore = queue.streamLength("dead");
    AtomicInteger attempts = new AtomicInteger();
    CountDownLatch deadLatch = new CountDownLatch(1);
    AtomicReference<String> deadError = new AtomicReference<>();

    StreamJobHandler failing =
        new StreamJobHandler() {
          @Override
          public void handle(StreamJob job) {
            attempts.incrementAndGet();
            throw new IllegalStateException("simulated-boom-" + job.attempt());
          }

          @Override
          public void onDeadLetter(StreamJob job, String error) {
            deadError.set(error);
            deadLatch.countDown();
          }
        };

    try (AutoCloseable sub = queue.subscribe(stream, "hrm", failing)) {
      queue.enqueue(stream, "job-fail-1", Map.of("runId", "r-fail"));
      assertThat(deadLatch.await(10, TimeUnit.SECONDS)).isTrue();
      assertThat(attempts.get()).isEqualTo(5);
      assertThat(deadError.get()).isEqualTo("simulated-boom-5");
      assertThat(queue.streamLength("dead")).isGreaterThan(deadBefore);
    }
  }
}
