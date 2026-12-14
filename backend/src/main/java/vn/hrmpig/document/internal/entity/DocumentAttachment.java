package vn.hrmpig.document.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/** A file another module owns (doc_attachment, ADR-0022). */
@Entity
@Table(name = "doc_attachment")
public class DocumentAttachment extends CompanyScopedEntity {

  @Column(name = "owner_module", nullable = false, length = 40)
  private String ownerModule;

  @Column(name = "storage_bucket", nullable = false, length = 120)
  private String storageBucket;

  @Column(name = "storage_key", nullable = false, length = 200)
  private String storageKey;

  @Column(name = "original_name", nullable = false, length = 255)
  private String originalName;

  @Column(name = "content_type", nullable = false, length = 150)
  private String contentType;

  @Column(name = "size_bytes", nullable = false)
  private long sizeBytes;

  @Column(name = "uploaded_by", nullable = false)
  private UUID uploadedBy;

  @Column(name = "uploaded_at", nullable = false)
  private Instant uploadedAt;

  /** JPA constructor. */
  protected DocumentAttachment() {}

  /** Records a stored file. */
  @SuppressWarnings("PMD.ExcessiveParameterList")
  public DocumentAttachment(
      UUID groupId,
      UUID companyId,
      String ownerModule,
      String storageBucket,
      String storageKey,
      String originalName,
      String contentType,
      long sizeBytes,
      UUID uploadedBy,
      Instant uploadedAt) {
    super(groupId, companyId);
    this.ownerModule = ownerModule;
    this.storageBucket = storageBucket;
    this.storageKey = storageKey;
    this.originalName = originalName;
    this.contentType = contentType;
    this.sizeBytes = sizeBytes;
    this.uploadedBy = uploadedBy;
    this.uploadedAt = uploadedAt;
  }

  public String getOwnerModule() {
    return ownerModule;
  }

  public String getStorageBucket() {
    return storageBucket;
  }

  public String getStorageKey() {
    return storageKey;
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

  public UUID getUploadedBy() {
    return uploadedBy;
  }

  public Instant getUploadedAt() {
    return uploadedAt;
  }
}
