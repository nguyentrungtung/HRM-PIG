package vn.hrmpig.notification.internal.service;

import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.document.AttachmentFacade;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.notification.internal.dto.AnnouncementAttachmentResponse;
import vn.hrmpig.notification.internal.dto.AnnouncementDetailResponse;
import vn.hrmpig.notification.internal.dto.AnnouncementResponse;
import vn.hrmpig.notification.internal.entity.Announcement;
import vn.hrmpig.notification.internal.entity.Notification;
import vn.hrmpig.notification.internal.repository.AnnouncementRepository;
import vn.hrmpig.notification.internal.repository.NotificationRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;
import vn.hrmpig.shared.PageResponse;

/** Read queries, read tracking, and attachment downloads for announcements (US-17). */
@Service
public class AnnouncementQueryService {

  private static final int DEFAULT_PAGE_SIZE = 20;

  private final AnnouncementRepository announcements;
  private final NotificationRepository notifications;
  private final OrganizationFacade organization;
  private final AnnouncementAttachments attachments;
  private final NotificationGuard guard;
  private final Clock clock;

  AnnouncementQueryService(
      AnnouncementRepository announcements,
      NotificationRepository notifications,
      OrganizationFacade organization,
      AnnouncementAttachments attachments,
      NotificationGuard guard,
      Clock clock) {
    this.announcements = announcements;
    this.notifications = notifications;
    this.organization = organization;
    this.attachments = attachments;
    this.guard = guard;
    this.clock = clock;
  }

  /** Lists announcements visible to the caller in {@code companyId}. */
  @Transactional(readOnly = true)
  public PageResponse<AnnouncementResponse> list(UUID companyId, int page, int size) {
    CallerAccess caller = guard.caller();
    if (!organization.companyVisible(companyId)) {
      throw new BusinessException(CommonErrorCode.NOT_FOUND, "Company not found");
    }
    boolean canManage = guard.canCreateAnnouncement(companyId);
    PageRequest pageable = PageRequest.of(Math.max(0, page), clampSize(size));
    Page<Announcement> found =
        canManage
            ? announcements.findByCompanyIdOrderByPublishedAtDesc(companyId, pageable)
            : announcements.findVisibleToRecipient(companyId, caller.accountId(), pageable);
    List<UUID> ids = found.getContent().stream().map(Announcement::getId).toList();
    Map<UUID, Instant> readAtByAnnouncement = readAtMap(ids, caller.accountId());
    Map<UUID, Integer> readCounts = canManage ? readCountMap(ids) : Map.of();
    return PageResponse.from(
        found.map(a ->
            new AnnouncementResponse(
                a.getId(),
                a.getTitle(),
                a.getTargetType(),
                a.getTargetUnitId(),
                a.getTargetUnitName(),
                a.getAuthorName(),
                a.getPublishedAt(),
                a.getRecipientCount(),
                readCounts.getOrDefault(a.getId(), 0),
                readAtByAnnouncement.get(a.getId()))));
  }

  /** Views an announcement detail and marks the recipient's notification as read. */
  @Transactional
  public AnnouncementDetailResponse get(UUID id) {
    CallerAccess caller = guard.caller();
    Announcement announcement = loadAuthorized(id, caller);
    Optional<Notification> recipientRow =
        notifications.findByAnnouncementIdAndRecipientAccountId(id, caller.accountId());
    Instant readAt = null;
    if (recipientRow.isPresent()) {
      Notification notification = recipientRow.get();
      if (notification.getReadAt() == null) {
        notification.markRead(clock.instant());
        notification = notifications.saveAndFlush(notification);
      }
      readAt = notification.getReadAt();
    }
    int readCount =
        guard.canCreateAnnouncement(announcement.getCompanyId())
            ? Math.toIntExact(notifications.countByAnnouncementIdAndReadAtIsNotNull(id))
            : 0;
    return toDetail(announcement, readCount, readAt);
  }

  /** Downloads an attachment belonging to {@code announcementId} after permission check. */
  @Transactional(readOnly = true)
  public AttachmentFacade.AttachmentContent downloadAttachment(
      UUID announcementId, UUID attachmentId) {
    CallerAccess caller = guard.caller();
    Announcement announcement = loadAuthorized(announcementId, caller);
    return attachments.load(announcement, attachmentId);
  }

  static AnnouncementDetailResponse toDetail(
      Announcement announcement, int readCount, Instant readAt) {
    List<AnnouncementAttachmentResponse> files =
        announcement.getAttachments().stream()
            .map(a ->
                new AnnouncementAttachmentResponse(
                    a.getAttachmentId(), a.getOriginalName(), a.getContentType(), a.getSizeBytes()))
            .toList();
    return new AnnouncementDetailResponse(
        announcement.getId(),
        announcement.getTitle(),
        announcement.getContent(),
        announcement.getTargetType(),
        announcement.getTargetUnitId(),
        announcement.getTargetUnitName(),
        announcement.getAuthorName(),
        announcement.getPublishedAt(),
        announcement.getRecipientCount(),
        readCount,
        readAt,
        files);
  }

  private Announcement loadAuthorized(UUID id, CallerAccess caller) {
    Announcement announcement =
        announcements
            .findById(id)
            .orElseThrow(
                () -> new BusinessException(CommonErrorCode.NOT_FOUND, "Announcement not found"));
    boolean canManage = guard.canCreateAnnouncement(announcement.getCompanyId());
    boolean isRecipient =
        notifications.findByAnnouncementIdAndRecipientAccountId(id, caller.accountId()).isPresent();
    if (!canManage && !isRecipient) {
      throw new BusinessException(
          CommonErrorCode.FORBIDDEN, "No right to access this announcement");
    }
    return announcement;
  }

  private Map<UUID, Instant> readAtMap(List<UUID> announcementIds, UUID accountId) {
    if (announcementIds.isEmpty()) {
      return Map.of();
    }
    Map<UUID, Instant> result = new HashMap<>();
    for (Notification n :
        notifications.findByAnnouncementIdInAndRecipientAccountId(announcementIds, accountId)) {
      if (n.getAnnouncementId() != null && n.getReadAt() != null) {
        result.put(n.getAnnouncementId(), n.getReadAt());
      }
    }
    return result;
  }

  private Map<UUID, Integer> readCountMap(List<UUID> announcementIds) {
    if (announcementIds.isEmpty()) {
      return Map.of();
    }
    Map<UUID, Integer> counts = new HashMap<>();
    for (Object[] row : notifications.countReadByAnnouncementIds(announcementIds)) {
      counts.put((UUID) row[0], Math.toIntExact((Long) row[1]));
    }
    return counts;
  }

  private static int clampSize(int size) {
    return size <= 0 ? DEFAULT_PAGE_SIZE : Math.min(size, PageResponse.MAX_SIZE);
  }
}
