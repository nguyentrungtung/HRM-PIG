package vn.hrmpig.notification.internal.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.notification.internal.dto.AnnouncementAttachmentResponse;
import vn.hrmpig.notification.internal.dto.AnnouncementDetailResponse;
import vn.hrmpig.notification.internal.dto.CreateAnnouncementRequest;
import vn.hrmpig.notification.internal.entity.Announcement;
import vn.hrmpig.notification.internal.entity.AnnouncementAttachment;
import vn.hrmpig.notification.internal.entity.Notification;
import vn.hrmpig.notification.internal.entity.NotificationKind;
import vn.hrmpig.notification.internal.repository.AnnouncementRepository;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;
import vn.hrmpig.shared.text.HtmlSanitizer;

/** Uploads attachments and publishes internal announcements with immediate notifications. */
@Service
public class AnnouncementService {

  private final AnnouncementRepository announcements;
  private final NotificationService notificationService;
  private final AnnouncementTargetResolver targetResolver;
  private final AnnouncementAttachments attachments;
  private final NotificationGuard guard;
  private final Clock clock;

  AnnouncementService(
      AnnouncementRepository announcements,
      NotificationService notificationService,
      AnnouncementTargetResolver targetResolver,
      AnnouncementAttachments attachments,
      NotificationGuard guard,
      Clock clock) {
    this.announcements = announcements;
    this.notificationService = notificationService;
    this.targetResolver = targetResolver;
    this.attachments = attachments;
    this.guard = guard;
    this.clock = clock;
  }

  /** Uploads and virus-scans an announcement attachment before publishing. */
  @Transactional
  public AnnouncementAttachmentResponse uploadAttachment(UUID companyId, MultipartFile file) {
    if (!targetResolver.companyVisible(companyId)) {
      throw new BusinessException(CommonErrorCode.NOT_FOUND, "Company not found");
    }
    guard.checkCreateAnnouncement(companyId);
    return attachments.upload(companyId, file);
  }

  /** Publishes an announcement, creates notifications immediately, and queues outbox e-mails. */
  @Transactional
  public AnnouncementDetailResponse publish(UUID companyId, CreateAnnouncementRequest request) {
    final CallerAccess caller = guard.caller();
    if (!targetResolver.companyVisible(companyId)) {
      throw new BusinessException(CommonErrorCode.NOT_FOUND, "Company not found");
    }
    guard.checkCreateAnnouncement(companyId);

    String cleanContent = HtmlSanitizer.clean(request.content());
    if (cleanContent == null) {
      throw new BusinessException(
          NotificationErrorCode.EMPTY_CONTENT, "Announcement content cannot be empty");
    }

    AnnouncementTargetResolver.ResolvedTarget target =
        targetResolver.resolve(companyId, caller, request.targetType(), request.targetUnitId());
    List<AnnouncementAttachment> resolvedAttachments =
        attachments.resolve(companyId, request.attachmentIds());
    String authorName = targetResolver.authorName(caller.accountId(), caller.email());
    Instant now = clock.instant();
    Announcement saved =
        announcements.saveAndFlush(
            new Announcement(
                target.groupId(),
                companyId,
                new Announcement.Details(
                    request.title().strip(),
                    cleanContent,
                    request.targetType(),
                    target.unitId(),
                    target.unitName(),
                    caller.accountId(),
                    authorName,
                    now,
                    target.recipientAccountIds().size(),
                    resolvedAttachments)));

    if (!target.recipientAccountIds().isEmpty()) {
      notificationService.createAndQueueEmails(
          target.groupId(),
          companyId,
          target.recipientAccountIds(),
          new Notification.Details(
              NotificationKind.ANNOUNCEMENT,
              NotificationService.truncate(saved.getTitle(), 200),
              NotificationService.truncate(plainText(cleanContent), 500),
              "/announcements/" + saved.getId(),
              null,
              saved.getId()));
    }
    return AnnouncementQueryService.toDetail(saved, 0, null);
  }

  private static String plainText(String html) {
    return html.replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ").trim();
  }
}
