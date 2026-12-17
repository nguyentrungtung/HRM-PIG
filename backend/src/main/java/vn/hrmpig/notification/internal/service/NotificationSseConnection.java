package vn.hrmpig.notification.internal.service;

import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.ReentrantLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Single open SSE connection wrapping {@link SseEmitter} with a virtual-thread-safe {@link
 * ReentrantLock} so concurrent sends and completion never race or pin virtual threads (ADR-0024).
 */
final class NotificationSseConnection {

  private static final Logger LOG = LoggerFactory.getLogger(NotificationSseConnection.class);

  private final UUID companyId;
  private final UUID accountId;
  private final String sessionId;
  private final SseEmitter emitter;
  private final ReentrantLock sendLock = new ReentrantLock();
  private final AtomicBoolean closed = new AtomicBoolean();

  NotificationSseConnection(UUID companyId, UUID accountId, String sessionId, SseEmitter emitter) {
    this.companyId = companyId;
    this.accountId = accountId;
    this.sessionId = sessionId;
    this.emitter = emitter;
  }

  UUID companyId() {
    return companyId;
  }

  UUID accountId() {
    return accountId;
  }

  String sessionId() {
    return sessionId;
  }

  SseEmitter emitter() {
    return emitter;
  }

  boolean markClosed() {
    return closed.compareAndSet(false, true);
  }

  /** Sends an SSE frame; returns {@code false} if the connection is dead and must be removed. */
  boolean send(SseEmitter.SseEventBuilder builder) {
    if (closed.get()) {
      return false;
    }
    sendLock.lock();
    try {
      if (closed.get()) {
        return false;
      }
      emitter.send(builder);
      return true;
    } catch (IOException | IllegalStateException ex) {
      LOG.debug("Closing dead SSE connection accountId={} reason={}", accountId, ex.getMessage());
      completeWithoutLock();
      return false;
    } finally {
      sendLock.unlock();
    }
  }

  void completeQuietly() {
    sendLock.lock();
    try {
      completeWithoutLock();
    } finally {
      sendLock.unlock();
    }
  }

  private void completeWithoutLock() {
    try {
      emitter.complete();
    } catch (RuntimeException ex) {
      LOG.debug("Ignoring SSE complete error accountId={}: {}", accountId, ex.getMessage());
    }
  }
}
