package vn.hrmpig.notification.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/** In-app notification with independent e-mail delivery tracking (US-16, US-17, BR-19). */
@Entity
@Table(name = "ntf_notification")
public class Notification extends CompanyScopedEntity {

  @Column(name = "recipient_account_id", nullable = false, updatable = false)
  private UUID recipientAccountId;

  @Enumerated(EnumType.STRING)
  @Column(name = "kind", nullable = false, updatable = false)
  private NotificationKind kind;

  @Column(name = "title", nullable = false, length = 200, updatable = false)
  private String title;

  @Column(name = "body", nullable = false, length = 500, updatable = false)
  private String body;

  @Column(name = "link", nullable = false, length = 300, updatable = false)
  private String link;

  @Column(name = "reference_id", updatable = false)
  private UUID referenceId;

  @Column(name = "announcement_id", updatable = false)
  private UUID announcementId;

  @Column(name = "read_at")
  private Instant readAt;

  @Column(name = "email_sent_at")
  private Instant emailSentAt;

  /** For JPA only. */
  protected Notification() {}

  /** Creates an unread, un-emailed notification for {@code recipientAccountId}. */
  public Notification(UUID groupId, UUID companyId, UUID recipientAccountId, Details details) {
    super(groupId, companyId);
    this.recipientAccountId = recipientAccountId;
    this.kind = details.kind();
    this.title = details.title();
    this.body = details.body();
    this.link = details.link();
    this.referenceId = details.referenceId();
    this.announcementId = details.announcementId();
  }

  /** Notification message payload. */
  public record Details(
      NotificationKind kind,
      String title,
      String body,
      String link,
      UUID referenceId,
      UUID announcementId) {}

  /** Marks this notification as read if not already read. */
  public void markRead(Instant at) {
    if (this.readAt == null) {
      this.readAt = at;
    }
  }

  /** Marks the notification e-mail as sent. */
  public void markEmailSent(Instant at) {
    if (this.emailSentAt == null) {
      this.emailSentAt = at;
    }
  }

  public UUID getRecipientAccountId() {
    return recipientAccountId;
  }

  public NotificationKind getKind() {
    return kind;
  }

  public String getTitle() {
    return title;
  }

  public String getBody() {
    return body;
  }

  public String getLink() {
    return link;
  }

  public UUID getReferenceId() {
    return referenceId;
  }

  public UUID getAnnouncementId() {
    return announcementId;
  }

  public Instant getReadAt() {
    return readAt;
  }

  public Instant getEmailSentAt() {
    return emailSentAt;
  }
}
