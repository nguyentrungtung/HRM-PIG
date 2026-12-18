package vn.hrmpig.notification.internal.service;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import vn.hrmpig.document.AttachmentFacade;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.DataScope;
import vn.hrmpig.notification.internal.dto.AnnouncementAttachmentResponse;
import vn.hrmpig.notification.internal.dto.AnnouncementDetailResponse;
import vn.hrmpig.notification.internal.dto.AnnouncementResponse;
import vn.hrmpig.notification.internal.entity.Announcement;
import vn.hrmpig.notification.internal.entity.AnnouncementTargetType;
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
  private final NotificationService notificationService;
  private final TransactionTemplate readOnlyTx;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  AnnouncementQueryService(
      AnnouncementRepository announcements,
      NotificationRepository notifications,
      OrganizationFacade organization,
      AnnouncementAttachments attachments,
      NotificationGuard guard,
      NotificationService notificationService,
      PlatformTransactionManager txManager) {
    this.announcements = announcements;
    this.notifications = notifications;
    this.organization = organization;
    this.attachments = attachments;
    this.guard = guard;
    this.notificationService = notificationService;
    this.readOnlyTx = new TransactionTemplate(txManager);
    this.readOnlyTx.setReadOnly(true);
  }

  /** Lists announcements visible to the caller in {@code companyId}. */
  @Transactional(readOnly = true)
  public PageResponse<AnnouncementResponse> list(UUID companyId, int page, int size) {
    CallerAccess caller = guard.caller();
    if (!organization.companyVisible(companyId)) {
      throw new BusinessException(CommonErrorCode.NOT_FOUND, "Company not found");
    }
    boolean canCreate = guard.canCreateAnnouncement(companyId);
    PageRequest pageable = PageRequest.of(Math.max(0, page), clampSize(size));
    Page<Announcement> found = queryPage(companyId, caller, canCreate, pageable);
    List<UUID> ids = found.getContent().stream().map(Announcement::getId).toList();
    Map<UUID, Instant> readAtByAnnouncement = readAtMap(ids, caller.accountId());
    Map<UUID, Integer> readCounts = canCreate ? readCountMap(ids) : Map.of();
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
                canManage(caller, a) ? readCounts.getOrDefault(a.getId(), 0) : 0,
                readAtByAnnouncement.get(a.getId()))));
  }

  /** Views an announcement detail and marks the recipient's notification as read. */
  @Transactional
  public AnnouncementDetailResponse get(UUID id) {
    CallerAccess caller = guard.caller();
    Announcement announcement = loadAuthorized(id, caller);
    Instant readAt = notificationService.markAnnouncementRead(id, caller.accountId());
    int readCount =
        canManage(caller, announcement)
            ? Math.toIntExact(notifications.countByAnnouncementIdAndReadAtIsNotNull(id))
            : 0;
    return toDetail(announcement, readCount, readAt);
  }

  /** Downloads an attachment belonging to {@code announcementId} with S3 I/O outside DB TX. */
  public AttachmentFacade.AttachmentContent downloadAttachment(
      UUID announcementId, UUID attachmentId) {
    CallerAccess caller = guard.caller();
    readOnlyTx.executeWithoutResult(status -> {
      Announcement announcement = loadAuthorized(announcementId, caller);
      if (!announcement.hasAttachment(attachmentId)) {
        throw new BusinessException(CommonErrorCode.NOT_FOUND, "Attachment not found");
      }
    });
    return attachments.read(attachmentId);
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

  private Page<Announcement> queryPage(
      UUID companyId, CallerAccess caller, boolean canCreate, PageRequest pageable) {
    if (!canCreate) {
      return announcements.findVisibleToRecipient(companyId, caller.accountId(), pageable);
    }
    if (caller.reaches(companyId, null, null)) {
      return announcements.findByCompanyIdOrderByPublishedAtDesc(companyId, pageable);
    }
    DataScope.CompanyReach reach = caller.scope().companies().get(companyId);
    Set<UUID> unitIds = reach == null ? Set.of() : reach.unitIds();
    return unitIds.isEmpty()
        ? announcements.findVisibleToRecipient(companyId, caller.accountId(), pageable)
        : announcements.findVisibleToScopedCreator(
            companyId, caller.accountId(), unitIds, pageable);
  }

  private boolean canManage(CallerAccess caller, Announcement announcement) {
    if (!guard.canCreateAnnouncement(announcement.getCompanyId())) {
      return false;
    }
    UUID unitId =
        announcement.getTargetType() == AnnouncementTargetType.COMPANY
            ? null
            : announcement.getTargetUnitId();
    return caller.reaches(announcement.getCompanyId(), unitId, null);
  }

  private Announcement loadAuthorized(UUID id, CallerAccess caller) {
    Announcement announcement =
        announcements
            .findById(id)
            .orElseThrow(
                () -> new BusinessException(CommonErrorCode.NOT_FOUND, "Announcement not found"));
    boolean canManage = canManage(caller, announcement);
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
