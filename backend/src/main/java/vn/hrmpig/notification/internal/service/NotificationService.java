package vn.hrmpig.notification.internal.service;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.notification.internal.dto.NotificationResponse;
import vn.hrmpig.notification.internal.dto.NotificationStreamEvent;
import vn.hrmpig.notification.internal.dto.NotificationStreamReason;
import vn.hrmpig.notification.internal.dto.ReadAllResponse;
import vn.hrmpig.notification.internal.dto.UnreadCountResponse;
import vn.hrmpig.notification.internal.entity.Notification;
import vn.hrmpig.notification.internal.repository.NotificationRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;
import vn.hrmpig.shared.PageResponse;

/** Manages in-app notifications and triggers outbox e-mail delivery (US-16, US-17). */
@Service
public class NotificationService {

  private static final int DEFAULT_PAGE_SIZE = 20;
  private static final int EMAIL_OUTBOX_BATCH_SIZE = 100;

  private final NotificationRepository notifications;
  private final OrganizationFacade organization;
  private final NotificationGuard guard;
  private final ApplicationEventPublisher events;
  private final NotificationSseService sse;
  private final Clock clock;

  NotificationService(
      NotificationRepository notifications,
      OrganizationFacade organization,
      NotificationGuard guard,
      ApplicationEventPublisher events,
      NotificationSseService sse,
      Clock clock) {
    this.notifications = notifications;
    this.organization = organization;
    this.guard = guard;
    this.events = events;
    this.sse = sse;
    this.clock = clock;
  }

  /** Lists the caller's notifications in {@code companyId}, newest first. */
  @Transactional(readOnly = true)
  public PageResponse<NotificationResponse> list(
      UUID companyId, boolean unreadOnly, int page, int size) {
    CallerAccess caller = guard.caller();
    if (!organization.companyVisible(companyId)) {
      throw new BusinessException(CommonErrorCode.NOT_FOUND, "Company not found");
    }
    Pageable pageable = PageRequest.of(Math.max(0, page), clampSize(size));
    Page<Notification> found =
        unreadOnly
            ? notifications.findByCompanyIdAndRecipientAccountIdAndReadAtIsNullOrderByCreatedAtDesc(
                companyId, caller.accountId(), pageable)
            : notifications.findByCompanyIdAndRecipientAccountIdOrderByCreatedAtDesc(
                companyId, caller.accountId(), pageable);
    return PageResponse.from(found.map(NotificationService::toResponse));
  }

  /** Count of unread notifications for the caller in {@code companyId}. */
  @Transactional(readOnly = true)
  public UnreadCountResponse unreadCount(UUID companyId) {
    CallerAccess caller = guard.caller();
    if (!organization.companyVisible(companyId)) {
      throw new BusinessException(CommonErrorCode.NOT_FOUND, "Company not found");
    }
    return new UnreadCountResponse(
        notifications.countByCompanyIdAndRecipientAccountIdAndReadAtIsNull(
            companyId, caller.accountId()));
  }

  /** Marks one notification belonging to the caller as read. */
  @Transactional
  public NotificationResponse markRead(UUID id) {
    CallerAccess caller = guard.caller();
    Notification notification =
        notifications
            .findById(id)
            .orElseThrow(
                () -> new BusinessException(CommonErrorCode.NOT_FOUND, "Notification not found"));
    if (!notification.getRecipientAccountId().equals(caller.accountId())) {
      throw new BusinessException(CommonErrorCode.FORBIDDEN, "No right to modify notification");
    }
    if (notification.getReadAt() == null) {
      Instant now = clock.instant();
      notification.markRead(now);
      notification = notifications.saveAndFlush(notification);
      publishSignal(
          notification.getCompanyId(),
          Set.of(caller.accountId()),
          new NotificationStreamEvent(
              NotificationStreamReason.READ, notification.getKind(), notification.getId(), now));
    }
    return toResponse(notification);
  }

  /** Marks all unread notifications of the caller in {@code companyId} as read. */
  @Transactional
  public ReadAllResponse markAllRead(UUID companyId) {
    CallerAccess caller = guard.caller();
    if (!organization.companyVisible(companyId)) {
      throw new BusinessException(CommonErrorCode.NOT_FOUND, "Company not found");
    }
    Instant now = clock.instant();
    int updated = notifications.markAllRead(companyId, caller.accountId(), now);
    if (updated > 0) {
      publishSignal(
          companyId,
          Set.of(caller.accountId()),
          new NotificationStreamEvent(NotificationStreamReason.READ, null, null, now));
    }
    return new ReadAllResponse(updated);
  }

  /** Marks the announcement's recipient notification read and emits a read sync signal. */
  Instant markAnnouncementRead(UUID announcementId, UUID recipientAccountId) {
    return notifications
        .findByAnnouncementIdAndRecipientAccountId(announcementId, recipientAccountId)
        .map(notification -> {
          if (notification.getReadAt() == null) {
            Instant now = clock.instant();
            notification.markRead(now);
            notification = notifications.saveAndFlush(notification);
            publishSignal(
                notification.getCompanyId(),
                Set.of(recipientAccountId),
                new NotificationStreamEvent(
                    NotificationStreamReason.READ,
                    notification.getKind(),
                    notification.getId(),
                    now));
          }
          return notification.getReadAt();
        })
        .orElse(null);
  }

  /** Count of unread notifications for {@code accountId} inside {@code companyId}. */
  @Transactional(readOnly = true)
  long unreadCountFor(UUID companyId, UUID accountId) {
    return notifications.countByCompanyIdAndRecipientAccountIdAndReadAtIsNull(companyId, accountId);
  }

  /** Saves in-app notifications immediately and publishes {@link NotificationEmailRequested}. */
  void createAndQueueEmails(
      UUID groupId,
      UUID companyId,
      Collection<UUID> recipientAccountIds,
      Notification.Details details) {
    Set<UUID> uniqueRecipients = new LinkedHashSet<>();
    for (UUID id : recipientAccountIds) {
      if (id != null) {
        uniqueRecipients.add(id);
      }
    }
    if (uniqueRecipients.isEmpty()) {
      return;
    }
    List<UUID> createdIds = new ArrayList<>(uniqueRecipients.size());
    for (UUID accountId : uniqueRecipients) {
      Notification saved =
          notifications.save(new Notification(groupId, companyId, accountId, details));
      createdIds.add(saved.getId());
    }
    notifications.flush();
    for (int i = 0; i < createdIds.size(); i += EMAIL_OUTBOX_BATCH_SIZE) {
      int end = Math.min(i + EMAIL_OUTBOX_BATCH_SIZE, createdIds.size());
      events.publishEvent(
          new NotificationEmailRequested(companyId, List.copyOf(createdIds.subList(i, end))));
    }
    UUID singleId = createdIds.size() == 1 ? createdIds.getFirst() : null;
    publishSignal(
        companyId,
        Set.copyOf(uniqueRecipients),
        new NotificationStreamEvent(
            NotificationStreamReason.CREATED, details.kind(), singleId, clock.instant()));
  }

  private void publishSignal(
      UUID companyId, Set<UUID> recipientAccountIds, NotificationStreamEvent event) {
    sse.publishAfterCommit(new NotificationStreamSignal(companyId, recipientAccountIds, event));
  }

  void markEmailSent(UUID notificationId, Instant at) {
    notifications
        .findById(notificationId)
        .ifPresent(n -> {
          n.markEmailSent(at);
          notifications.saveAndFlush(n);
        });
  }

  static String truncate(String value, int maxLength) {
    if (value == null) {
      return "";
    }
    String stripped = value.strip();
    return stripped.length() <= maxLength ? stripped : stripped.substring(0, maxLength - 1) + "…";
  }

  private static int clampSize(int size) {
    if (size <= 0) {
      return DEFAULT_PAGE_SIZE;
    }
    return Math.min(size, PageResponse.MAX_SIZE);
  }

  private static NotificationResponse toResponse(Notification n) {
    return new NotificationResponse(
        n.getId(),
        n.getKind(),
        n.getTitle(),
        n.getBody(),
        n.getLink(),
        n.getReferenceId(),
        n.getAnnouncementId(),
        n.getReadAt(),
        n.getCreatedAt());
  }
}
