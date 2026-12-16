package vn.hrmpig.notification.internal.entity;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/** Internal company or unit-subtree announcement with attached files (US-17). */
@Entity
@Table(name = "ntf_announcement")
public class Announcement extends CompanyScopedEntity {

  @Column(name = "title", nullable = false, length = 200, updatable = false)
  private String title;

  @Column(name = "content", nullable = false, updatable = false)
  private String content;

  @Enumerated(EnumType.STRING)
  @Column(name = "target_type", nullable = false, length = 12, updatable = false)
  private AnnouncementTargetType targetType;

  @Column(name = "target_unit_id", updatable = false)
  private UUID targetUnitId;

  @Column(name = "target_unit_name", length = 200, updatable = false)
  private String targetUnitName;

  @Column(name = "author_account_id", nullable = false, updatable = false)
  private UUID authorAccountId;

  @Column(name = "author_name", nullable = false, length = 200, updatable = false)
  private String authorName;

  @Column(name = "published_at", nullable = false, updatable = false)
  private Instant publishedAt;

  @Column(name = "recipient_count", nullable = false, updatable = false)
  private int recipientCount;

  @ElementCollection(fetch = FetchType.LAZY)
  @CollectionTable(
      name = "ntf_announcement_attachment",
      joinColumns = @JoinColumn(name = "announcement_id"))
  @OrderBy("originalName asc")
  private List<AnnouncementAttachment> attachments = new ArrayList<>();

  /** For JPA only. */
  protected Announcement() {}

  /** Creates a published announcement with resolved recipients and attachments. */
  public Announcement(UUID groupId, UUID companyId, Details details) {
    super(groupId, companyId);
    this.title = details.title();
    this.content = details.content();
    this.targetType = details.targetType();
    this.targetUnitId = details.targetUnitId();
    this.targetUnitName = details.targetUnitName();
    this.authorAccountId = details.authorAccountId();
    this.authorName = details.authorName();
    this.publishedAt = details.publishedAt();
    this.recipientCount = details.recipientCount();
    this.attachments = new ArrayList<>(details.attachments());
  }

  /** Attributes required to publish an announcement. */
  public record Details(
      String title,
      String content,
      AnnouncementTargetType targetType,
      UUID targetUnitId,
      String targetUnitName,
      UUID authorAccountId,
      String authorName,
      Instant publishedAt,
      int recipientCount,
      List<AnnouncementAttachment> attachments) {}

  /** Checks whether {@code attachmentId} belongs to this announcement. */
  public boolean hasAttachment(UUID attachmentId) {
    return attachments.stream().anyMatch(a -> a.getAttachmentId().equals(attachmentId));
  }

  public String getTitle() {
    return title;
  }

  public String getContent() {
    return content;
  }

  public AnnouncementTargetType getTargetType() {
    return targetType;
  }

  public UUID getTargetUnitId() {
    return targetUnitId;
  }

  public String getTargetUnitName() {
    return targetUnitName;
  }

  public UUID getAuthorAccountId() {
    return authorAccountId;
  }

  public String getAuthorName() {
    return authorName;
  }

  public Instant getPublishedAt() {
    return publishedAt;
  }

  public int getRecipientCount() {
    return recipientCount;
  }

  public List<AnnouncementAttachment> getAttachments() {
    return List.copyOf(attachments);
  }
}
