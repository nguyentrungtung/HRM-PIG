package vn.hrmpig.notification.internal.service;

import java.io.IOException;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;
import vn.hrmpig.document.AttachmentFacade;
import vn.hrmpig.notification.internal.dto.AnnouncementAttachmentResponse;
import vn.hrmpig.notification.internal.entity.Announcement;
import vn.hrmpig.notification.internal.entity.AnnouncementAttachment;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;

/** Upload, metadata resolution, and download of virus-scanned announcement attachments. */
@Component
class AnnouncementAttachments {

  private static final int MAX_ATTACHMENTS = 5;
  private static final int MAX_FILE_BYTES = 20 * 1024 * 1024;
  private static final String OWNER_MODULE = "notification";
  private static final Set<String> ALLOWED_TYPES =
      Set.of(
          "application/pdf",
          "image/jpeg",
          "image/png",
          "image/webp",
          "image/gif",
          "application/msword",
          "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
          "application/vnd.ms-excel",
          "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
          "application/vnd.ms-powerpoint",
          "application/vnd.openxmlformats-officedocument.presentationml.presentation",
          "text/plain",
          "text/csv");

  private final AttachmentFacade attachments;

  AnnouncementAttachments(AttachmentFacade attachments) {
    this.attachments = attachments;
  }

  AnnouncementAttachmentResponse upload(UUID companyId, MultipartFile file) {
    AttachmentFacade.StoredAttachment stored =
        attachments.store(
            companyId,
            OWNER_MODULE,
            file == null ? null : file.getOriginalFilename(),
            readBytes(file),
            ALLOWED_TYPES,
            MAX_FILE_BYTES);
    return new AnnouncementAttachmentResponse(
        stored.id(), stored.originalName(), stored.contentType(), stored.sizeBytes());
  }

  List<AnnouncementAttachment> resolve(UUID companyId, List<UUID> attachmentIds) {
    if (attachmentIds == null || attachmentIds.isEmpty()) {
      return List.of();
    }
    List<UUID> unique = attachmentIds.stream().filter(Objects::nonNull).distinct().toList();
    if (unique.size() > MAX_ATTACHMENTS) {
      throw new BusinessException(
          NotificationErrorCode.TOO_MANY_ATTACHMENTS,
          "Maximum " + MAX_ATTACHMENTS + " attachments allowed");
    }
    return unique.stream()
        .map(id -> {
          AttachmentFacade.StoredAttachment meta =
              attachments
                  .metadata(companyId, OWNER_MODULE, id)
                  .orElseThrow(() ->
                      new BusinessException(
                          NotificationErrorCode.ATTACHMENT_NOT_FOUND,
                          "Uploaded attachment not found"));
          return new AnnouncementAttachment(
              id, meta.originalName(), meta.contentType(), meta.sizeBytes());
        })
        .toList();
  }

  AttachmentFacade.AttachmentContent load(Announcement announcement, UUID attachmentId) {
    if (!announcement.hasAttachment(attachmentId)) {
      throw new BusinessException(CommonErrorCode.NOT_FOUND, "Attachment not found");
    }
    return attachments
        .read(attachmentId)
        .orElseThrow(
            () -> new BusinessException(CommonErrorCode.NOT_FOUND, "Attachment not found"));
  }

  private static byte[] readBytes(MultipartFile file) {
    if (file == null) {
      throw new BusinessException(NotificationErrorCode.INVALID_ATTACHMENT, "Missing file");
    }
    if (file.getSize() > MAX_FILE_BYTES) {
      throw new BusinessException(
          NotificationErrorCode.FILE_TOO_LARGE, "Attachment exceeds 20 MB limit");
    }
    try {
      return file.getBytes();
    } catch (IOException ex) {
      throw new BusinessException(
          NotificationErrorCode.INVALID_ATTACHMENT, "Cannot read uploaded file");
    }
  }
}
