package vn.hrmpig.notification.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.notification.internal.dto.NotificationStreamEvent;
import vn.hrmpig.notification.internal.dto.NotificationStreamReason;
import vn.hrmpig.notification.internal.entity.NotificationKind;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.redis.RedisPubSub;

/** Unit tests for after-commit ephemeral Pub/Sub publishing in {@link NotificationSseService}. */
class NotificationSseServiceTest {

  @AfterEach
  void clearTransactionSync() {
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
      TransactionSynchronizationManager.clearSynchronization();
    }
    TransactionSynchronizationManager.setActualTransactionActive(false);
  }

  @Test
  void publishesOnlyAfterTransactionCommitAndSkipsRollback() {
    RedisPubSub pubSub = mock(RedisPubSub.class);
    NotificationSseService service = newService(pubSub);
    NotificationStreamSignal signal = sampleSignal();

    TransactionSynchronizationManager.initSynchronization();
    TransactionSynchronizationManager.setActualTransactionActive(true);
    service.publishAfterCommit(signal);

    verify(pubSub, never()).publish(anyString(), anyString());
    assertThat(TransactionSynchronizationManager.getSynchronizations()).hasSize(1);

    // Rollback only invokes afterCompletion(STATUS_ROLLED_BACK), never afterCommit
    for (TransactionSynchronization sync :
        TransactionSynchronizationManager.getSynchronizations()) {
      sync.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
    }
    verify(pubSub, never()).publish(anyString(), anyString());

    // Commit invokes afterCommit -> publishes once
    for (TransactionSynchronization sync :
        TransactionSynchronizationManager.getSynchronizations()) {
      sync.afterCommit();
    }
    verify(pubSub).publish(eq(NotificationSseService.CHANNEL), anyString());
  }

  @Test
  void publishesImmediatelyOutsideTransactionAndIgnoresEmptyRecipients() {
    RedisPubSub pubSub = mock(RedisPubSub.class);
    NotificationSseService service = newService(pubSub);

    service.publishAfterCommit(
        new NotificationStreamSignal(
            UUID.randomUUID(),
            Set.of(),
            new NotificationStreamEvent(NotificationStreamReason.READ, null, null, Instant.EPOCH)));
    verify(pubSub, never()).publish(anyString(), anyString());

    service.publishAfterCommit(sampleSignal());
    verify(pubSub).publish(eq(NotificationSseService.CHANNEL), anyString());
  }

  private static NotificationSseService newService(RedisPubSub pubSub) {
    return new NotificationSseService(
        mock(NotificationGuard.class),
        mock(OrganizationFacade.class),
        mock(NotificationSseRegistry.class),
        pubSub,
        JsonMapper.builder().build());
  }

  private static NotificationStreamSignal sampleSignal() {
    return new NotificationStreamSignal(
        UUID.randomUUID(),
        Set.of(UUID.randomUUID()),
        new NotificationStreamEvent(
            NotificationStreamReason.CREATED,
            NotificationKind.ANNOUNCEMENT,
            UUID.randomUUID(),
            Instant.parse("2026-12-17T00:00:00Z")));
  }
}
