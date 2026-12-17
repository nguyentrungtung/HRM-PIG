package vn.hrmpig.notification.internal.service;

import jakarta.annotation.PreDestroy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.LongFunction;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.session.events.SessionDestroyedEvent;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import vn.hrmpig.notification.internal.dto.NotificationStreamEvent;
import vn.hrmpig.shared.BusinessException;

/**
 * Tracks live local {@link NotificationSseConnection} instances per account and session (ADR-0024).
 * Protects all map mutations under {@code admissionLock} while keeping all socket I/O ({@code send}
 * and {@code complete}) strictly outside the lock and virtual-thread safe. Enforces per-account
 * FIFO eviction and a global cap, emits periodic heartbeats, closes connections on {@link
 * SessionDestroyedEvent}, and drains cleanly before Tomcat graceful shutdown.
 */
@Component
@EnableConfigurationProperties(NotificationSseProperties.class)
class NotificationSseRegistry {

  private static final long RECONNECT_MILLIS = 3_000L;

  private final NotificationSseProperties properties;
  private final LongFunction<SseEmitter> emitterFactory;
  private final ConcurrentHashMap<UUID, CopyOnWriteArrayList<NotificationSseConnection>> byAccount =
      new ConcurrentHashMap<>();
  private final ConcurrentHashMap<String, CopyOnWriteArrayList<NotificationSseConnection>>
      bySession = new ConcurrentHashMap<>();
  private final AtomicInteger totalConnections = new AtomicInteger();
  private final AtomicBoolean shuttingDown = new AtomicBoolean();
  private final ReentrantLock admissionLock = new ReentrantLock();

  @Autowired
  NotificationSseRegistry(NotificationSseProperties properties) {
    this(properties, SseEmitter::new);
  }

  NotificationSseRegistry(
      NotificationSseProperties properties, LongFunction<SseEmitter> emitterFactory) {
    this.properties = properties;
    this.emitterFactory = emitterFactory;
  }

  SseEmitter register(UUID companyId, UUID accountId, String sessionId) {
    List<NotificationSseConnection> evicted = new ArrayList<>();
    NotificationSseConnection connection = admit(companyId, accountId, sessionId, evicted);
    evicted.forEach(NotificationSseConnection::completeQuietly);
    deliver(
        connection,
        SseEmitter.event()
            .name("connected")
            .reconnectTime(RECONNECT_MILLIS)
            .data(Map.of("companyId", companyId.toString())));
    return connection.emitter();
  }

  void sendTo(UUID companyId, Set<UUID> recipientAccountIds, NotificationStreamEvent event) {
    if (shuttingDown.get() || recipientAccountIds == null || recipientAccountIds.isEmpty()) {
      return;
    }
    for (UUID accountId : recipientAccountIds) {
      List<NotificationSseConnection> list = byAccount.get(accountId);
      if (list == null) {
        continue;
      }
      for (NotificationSseConnection conn : list) {
        if (conn.companyId().equals(companyId)) {
          deliver(conn, SseEmitter.event().name("notification").data(event));
        }
      }
    }
  }

  /** Local-only heartbeat for this instance's open sockets (no distributed lock). */
  @Scheduled(
      fixedRateString = "${app.notification.sse.heartbeat-interval:PT25S}",
      initialDelayString = "${app.notification.sse.heartbeat-interval:PT25S}")
  void sendHeartbeats() {
    if (shuttingDown.get()) {
      return;
    }
    for (List<NotificationSseConnection> list : byAccount.values()) {
      for (NotificationSseConnection conn : list) {
        deliver(conn, SseEmitter.event().comment("heartbeat"));
      }
    }
  }

  @EventListener
  void onSessionDestroyed(SessionDestroyedEvent event) {
    closeBySession(event.getSessionId());
  }

  void closeBySession(String sessionId) {
    if (sessionId == null || sessionId.isBlank()) {
      return;
    }
    List<NotificationSseConnection> detached;
    admissionLock.lock();
    try {
      List<NotificationSseConnection> list = bySession.remove(sessionId);
      if (list == null || list.isEmpty()) {
        return;
      }
      detached = new ArrayList<>(list);
      detached.forEach(this::detachLocked);
    } finally {
      admissionLock.unlock();
    }
    detached.forEach(NotificationSseConnection::completeQuietly);
  }

  int activeConnectionCount() {
    return totalConnections.get();
  }

  @EventListener
  void onContextClosed(ContextClosedEvent ignored) {
    shutdown();
  }

  @PreDestroy
  void shutdown() {
    if (!shuttingDown.compareAndSet(false, true)) {
      return;
    }
    List<NotificationSseConnection> all = new ArrayList<>();
    admissionLock.lock();
    try {
      byAccount.values().forEach(all::addAll);
      all.forEach(this::detachLocked);
    } finally {
      admissionLock.unlock();
    }
    all.forEach(NotificationSseConnection::completeQuietly);
  }

  private NotificationSseConnection admit(
      UUID companyId, UUID accountId, String sessionId, List<NotificationSseConnection> evicted) {
    admissionLock.lock();
    try {
      if (shuttingDown.get()) {
        throw new BusinessException(
            NotificationErrorCode.STREAM_CAPACITY_EXCEEDED, "Notification stream is shutting down");
      }
      CopyOnWriteArrayList<NotificationSseConnection> existing = byAccount.get(accountId);
      if (existing != null) {
        evictOverflow(existing, evicted);
      }
      if (totalConnections.get() >= properties.maxTotalConnections()) {
        throw new BusinessException(
            NotificationErrorCode.STREAM_CAPACITY_EXCEEDED,
            "Maximum concurrent notification streams reached");
      }
      NotificationSseConnection conn =
          new NotificationSseConnection(
              companyId,
              accountId,
              sessionId,
              emitterFactory.apply(properties.timeout().toMillis()));
      wireCallbacks(conn);
      byAccount.computeIfAbsent(accountId, ignored -> new CopyOnWriteArrayList<>()).add(conn);
      if (sessionId != null && !sessionId.isBlank()) {
        bySession.computeIfAbsent(sessionId, ignored -> new CopyOnWriteArrayList<>()).add(conn);
      }
      totalConnections.incrementAndGet();
      return conn;
    } finally {
      admissionLock.unlock();
    }
  }

  private void evictOverflow(
      CopyOnWriteArrayList<NotificationSseConnection> accountList,
      List<NotificationSseConnection> evicted) {
    while (accountList.size() >= properties.maxConnectionsPerAccount()) {
      NotificationSseConnection oldest = accountList.getFirst();
      detachLocked(oldest);
      evicted.add(oldest);
    }
  }

  private void wireCallbacks(NotificationSseConnection conn) {
    SseEmitter emitter = conn.emitter();
    emitter.onCompletion(() -> detach(conn));
    emitter.onTimeout(() -> {
      detach(conn);
      conn.completeQuietly();
    });
    emitter.onError(ex -> detach(conn));
  }

  private void deliver(NotificationSseConnection conn, SseEmitter.SseEventBuilder builder) {
    if (!conn.send(builder)) {
      detach(conn);
    }
  }

  private void detach(NotificationSseConnection conn) {
    admissionLock.lock();
    try {
      detachLocked(conn);
    } finally {
      admissionLock.unlock();
    }
  }

  private void detachLocked(NotificationSseConnection conn) {
    if (!conn.markClosed()) {
      return;
    }
    byAccount.computeIfPresent(
        conn.accountId(),
        (key, list) -> {
          list.remove(conn);
          return list.isEmpty() ? null : list;
        });
    String sessionId = conn.sessionId();
    if (sessionId != null && !sessionId.isBlank()) {
      bySession.computeIfPresent(
          sessionId,
          (key, list) -> {
            list.remove(conn);
            return list.isEmpty() ? null : list;
          });
    }
    totalConnections.decrementAndGet();
  }
}
