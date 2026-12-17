package vn.hrmpig.notification.internal.service;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;
import vn.hrmpig.shared.redis.RedisKeys;
import vn.hrmpig.shared.redis.RedisPubSub;

/**
 * Coordinates SSE subscriptions and cross-instance Redis Pub/Sub fan-out for notifications
 * (ADR-0024). Never holds a database transaction while streaming.
 */
@Service
public class NotificationSseService {

  static final String CHANNEL = RedisKeys.PUBSUB_PREFIX + "notifications";

  private static final Logger LOG = LoggerFactory.getLogger(NotificationSseService.class);

  private final NotificationGuard guard;
  private final OrganizationFacade organization;
  private final NotificationSseRegistry registry;
  private final RedisPubSub pubSub;
  private final JsonMapper json;
  private AutoCloseable subscription;

  NotificationSseService(
      NotificationGuard guard,
      OrganizationFacade organization,
      NotificationSseRegistry registry,
      RedisPubSub pubSub,
      JsonMapper json) {
    this.guard = guard;
    this.organization = organization;
    this.registry = registry;
    this.pubSub = pubSub;
    this.json = json;
  }

  @PostConstruct
  void start() {
    this.subscription = pubSub.subscribe(CHANNEL, this::onPubSubMessage);
  }

  @PreDestroy
  void stop() {
    if (subscription != null) {
      try {
        subscription.close();
      } catch (Exception ex) {
        LOG.debug("Failed to close notification Pub/Sub subscription: {}", ex.getMessage());
      }
    }
  }

  /** Opens an SSE stream for the caller in {@code companyId} after checking company visibility. */
  public SseEmitter subscribe(UUID companyId, String sessionId) {
    CallerAccess caller = guard.caller();
    if (!organization.companyVisible(companyId)) {
      throw new BusinessException(CommonErrorCode.NOT_FOUND, "Company not found");
    }
    return registry.register(companyId, caller.accountId(), sessionId);
  }

  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  void onSignal(NotificationStreamSignal signal) {
    if (signal.recipientAccountIds() == null || signal.recipientAccountIds().isEmpty()) {
      return;
    }
    try {
      String payload = json.writeValueAsString(signal);
      pubSub.publish(CHANNEL, payload);
    } catch (RuntimeException ex) {
      LOG.warn(
          "Failed to publish notification SSE signal companyId={} reason={}",
          signal.companyId(),
          ex.getMessage());
    }
  }

  void onPubSubMessage(String payload) {
    try {
      NotificationStreamSignal signal = json.readValue(payload, NotificationStreamSignal.class);
      if (signal == null || signal.companyId() == null || signal.event() == null) {
        return;
      }
      registry.sendTo(signal.companyId(), signal.recipientAccountIds(), signal.event());
    } catch (RuntimeException ex) {
      LOG.warn("Ignoring malformed notification Pub/Sub message: {}", ex.getMessage());
    }
  }
}
