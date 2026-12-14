package vn.hrmpig.advance.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Tracks receipt files uploaded for an advance via {@code AttachmentFacade}. */
@Entity
@Table(name = "adv_receipt")
public class AdvanceReceipt {

  @Id
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @Column(name = "group_id", nullable = false, updatable = false)
  private UUID groupId;

  @Column(name = "company_id", nullable = false, updatable = false)
  private UUID companyId;

  @Column(name = "advance_id", nullable = false, updatable = false)
  private UUID advanceId;

  @Column(name = "attachment_id", nullable = false, updatable = false)
  private UUID attachmentId;

  @Column(name = "original_name", nullable = false, length = 255, updatable = false)
  private String originalName;

  @Column(name = "content_type", nullable = false, length = 100, updatable = false)
  private String contentType;

  @Column(name = "size_bytes", nullable = false, updatable = false)
  private long sizeBytes;

  @Column(name = "uploaded_by", nullable = false, updatable = false)
  private UUID uploadedBy;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  /** JPA constructor. */
  protected AdvanceReceipt() {}

  /** Records a stored receipt attachment. */
  @SuppressWarnings("PMD.ExcessiveParameterList")
  public AdvanceReceipt(
      UUID id,
      UUID groupId,
      UUID companyId,
      UUID advanceId,
      UUID attachmentId,
      String originalName,
      String contentType,
      long sizeBytes,
      UUID uploadedBy,
      Instant createdAt) {
    this.id = id;
    this.groupId = groupId;
    this.companyId = companyId;
    this.advanceId = advanceId;
    this.attachmentId = attachmentId;
    this.originalName = originalName;
    this.contentType = contentType;
    this.sizeBytes = sizeBytes;
    this.uploadedBy = uploadedBy;
    this.createdAt = createdAt;
  }

  public UUID getId() {
    return id;
  }

  public UUID getAdvanceId() {
    return advanceId;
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
