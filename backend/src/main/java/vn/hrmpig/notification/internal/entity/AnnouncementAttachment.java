package vn.hrmpig.notification.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.util.UUID;

/** Attachment metadata linked to an {@link Announcement} (US-17, BR-22). */
@Embeddable
public class AnnouncementAttachment {

  @Column(name = "attachment_id", nullable = false)
  private UUID attachmentId;

  @Column(name = "original_name", nullable = false, length = 255)
  private String originalName;

  @Column(name = "content_type", nullable = false, length = 100)
  private String contentType;

  @Column(name = "size_bytes", nullable = false)
  private long sizeBytes;

  /** For JPA only. */
  protected AnnouncementAttachment() {}

  /** Creates attachment metadata for an announcement. */
  public AnnouncementAttachment(
      UUID attachmentId, String originalName, String contentType, long sizeBytes) {
    this.attachmentId = attachmentId;
    this.originalName = originalName;
    this.contentType = contentType;
    this.sizeBytes = sizeBytes;
  }

  public UUID getAttachmentId() {
    return attachmentId;
  }

  public String getOriginalName() {
    return originalName;
  }

  public String getContentType() {
    return contentType;
  }

  public long getSizeBytes() {
    return sizeBytes;
  }
}
