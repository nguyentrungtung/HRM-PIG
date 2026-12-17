package vn.hrmpig.notification.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.session.MapSession;
import org.springframework.session.events.SessionDeletedEvent;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import vn.hrmpig.notification.internal.dto.NotificationStreamEvent;
import vn.hrmpig.notification.internal.dto.NotificationStreamReason;
import vn.hrmpig.notification.internal.entity.NotificationKind;
import vn.hrmpig.shared.BusinessException;

class NotificationSseRegistryTest {

  @Test
  void enforcesPerAccountFifoCapGlobalCapHeartbeatsAndGracefulShutdown() {
    NotificationSseProperties props =
        new NotificationSseProperties(Duration.ofMinutes(4), Duration.ofSeconds(25), 5, 5);
    List<RecordingEmitter> created = new ArrayList<>();
    NotificationSseRegistry registry =
        new NotificationSseRegistry(
            props,
            timeout -> {
              RecordingEmitter emitter = new RecordingEmitter(timeout);
              created.add(emitter);
              return emitter;
            });

    UUID companyA = UUID.randomUUID();
    final UUID companyB = UUID.randomUUID();
    UUID account1 = UUID.randomUUID();
    final UUID account2 = UUID.randomUUID();

    // Register 5 connections for account1 (fills per-account cap AND global cap=5)
    for (int i = 0; i < 5; i++) {
      registry.register(companyA, account1, "sess-" + i);
    }
    assertThat(registry.activeConnectionCount()).isEqualTo(5);
    assertThat(created).allSatisfy(e -> assertThat(e.sentCount.get()).isEqualTo(1));

    // Another account rejected cleanly when global cap is full
    assertThatThrownBy(() -> registry.register(companyA, account2, "sess-other"))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(NotificationErrorCode.STREAM_CAPACITY_EXCEEDED);

    // 6th connection for account1 evicts oldest (index 0) FIFO and succeeds
    registry.register(companyA, account1, "sess-5");
    assertThat(created.get(0).completed.get()).isTrue();
    assertThat(registry.activeConnectionCount()).isEqualTo(5);

    // Send targets only matching (companyA, account1); non-matching companyB gets nothing
    NotificationStreamEvent event =
        new NotificationStreamEvent(
            NotificationStreamReason.CREATED,
            NotificationKind.REQUEST_ASSIGNED,
            UUID.randomUUID(),
            Instant.parse("2026-12-17T05:00:00Z"));
    registry.sendTo(companyB, Set.of(account1), event);
    assertThat(created.get(1).sentCount.get()).isEqualTo(1);

    registry.sendTo(companyA, Set.of(account1, account2), event);
    for (int i = 1; i <= 5; i++) {
      assertThat(created.get(i).sentCount.get()).isEqualTo(2);
    }

    // Broken pipe on heartbeat cleans up dead emitter without throwing
    created.get(1).failNextSend.set(true);
    registry.sendHeartbeats();
    assertThat(registry.activeConnectionCount()).isEqualTo(4);
    assertThat(created.get(2).sentCount.get()).isEqualTo(3);

    // SessionDestroyedEvent closes only emitters for that sessionId
    registry.onSessionDestroyed(new SessionDeletedEvent(this, new MapSession("sess-2")));
    assertThat(created.get(2).completed.get()).isTrue();
    assertThat(registry.activeConnectionCount()).isEqualTo(3);

    // Graceful shutdown closes all remaining emitters and rejects new ones
    registry.shutdown();
    assertThat(registry.activeConnectionCount()).isZero();
    assertThat(created.get(3).completed.get()).isTrue();
    assertThat(created.get(4).completed.get()).isTrue();
    assertThat(created.get(5).completed.get()).isTrue();
    assertThatThrownBy(() -> registry.register(companyA, account1, "sess-after"))
        .isInstanceOf(BusinessException.class)
        .extracting("errorCode")
        .isEqualTo(NotificationErrorCode.STREAM_CAPACITY_EXCEEDED);
  }

  @Test
  void concurrentRegisterDetachAndSessionRevocationNeverLeaksOrThrows() throws Exception {
    NotificationSseProperties props =
        new NotificationSseProperties(Duration.ofMinutes(4), Duration.ofSeconds(25), 5, 50);
    List<RecordingEmitter> created = new CopyOnWriteArrayList<>();
    NotificationSseRegistry registry =
        new NotificationSseRegistry(
            props,
            timeout -> {
              RecordingEmitter emitter = new RecordingEmitter(timeout);
              created.add(emitter);
              return emitter;
            });

    UUID companyId = UUID.randomUUID();
    UUID accountId = UUID.randomUUID();
    int workers = 8;
    int iterations = 40;
    CountDownLatch start = new CountDownLatch(1);
    AtomicReference<Throwable> failure = new AtomicReference<>();

    try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
      for (int w = 0; w < workers; w++) {
        String sessionId = "sess-" + (w % 3);
        pool.submit(() -> {
          try {
            start.await();
            for (int i = 0; i < iterations; i++) {
              SseEmitter emitter = registry.register(companyId, accountId, sessionId);
              if (i % 2 == 0) {
                emitter.complete();
              } else {
                registry.closeBySession(sessionId);
              }
            }
          } catch (Throwable ex) {
            failure.compareAndSet(null, ex);
          }
        });
      }
      start.countDown();
      pool.shutdown();
      assertThat(pool.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
    }

    assertThat(failure.get()).isNull();
    registry.closeBySession("sess-0");
    registry.closeBySession("sess-1");
    registry.closeBySession("sess-2");
    assertThat(registry.activeConnectionCount()).isZero();
    assertThat(created).allSatisfy(e -> assertThat(e.completed.get()).isTrue());
  }

  @Test
  void singleConnectionPerAccountEvictsOldestWithoutOrphaningReplacement() {
    NotificationSseProperties props =
        new NotificationSseProperties(Duration.ofMinutes(4), Duration.ofSeconds(25), 1, 10);
    List<RecordingEmitter> created = new ArrayList<>();
    NotificationSseRegistry registry =
        new NotificationSseRegistry(
            props,
            timeout -> {
              RecordingEmitter emitter = new RecordingEmitter(timeout);
              created.add(emitter);
              return emitter;
            });

    UUID companyId = UUID.randomUUID();
    UUID accountId = UUID.randomUUID();
    registry.register(companyId, accountId, "s1");
    registry.register(companyId, accountId, "s2");
    assertThat(created.get(0).completed.get()).isTrue();
    assertThat(registry.activeConnectionCount()).isEqualTo(1);

    NotificationStreamEvent event =
        new NotificationStreamEvent(
            NotificationStreamReason.CREATED,
            NotificationKind.ANNOUNCEMENT,
            UUID.randomUUID(),
            Instant.parse("2026-12-17T05:30:00Z"));
    registry.sendTo(companyId, Set.of(accountId), event);
    assertThat(created.get(1).sentCount.get()).isEqualTo(2);

    registry.closeBySession("s2");
    assertThat(created.get(1).completed.get()).isTrue();
    assertThat(registry.activeConnectionCount()).isZero();
  }

  private static final class RecordingEmitter extends SseEmitter {
    private final AtomicInteger sentCount = new AtomicInteger();
    private final AtomicBoolean completed = new AtomicBoolean();
    private final AtomicBoolean failNextSend = new AtomicBoolean();
    private Runnable completionCallback;

    RecordingEmitter(long timeout) {
      super(timeout);
    }

    @Override
    public void send(SseEventBuilder builder) throws IOException {
      if (failNextSend.compareAndSet(true, false)) {
        throw new IOException("Broken pipe");
      }
      sentCount.incrementAndGet();
    }

    @Override
    public void onCompletion(Runnable callback) {
      this.completionCallback = callback;
      super.onCompletion(callback);
    }

    @Override
    public void complete() {
      completed.set(true);
      if (completionCallback != null) {
        completionCallback.run();
      }
      super.complete();
    }
  }
}
