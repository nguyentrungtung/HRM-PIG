package vn.hrmpig.document.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/** Immutable version snapshot of a company library document (PHIEN_BAN, US-27, BR-24). */
@Entity
@Table(name = "doc_library_version")
public class LibraryDocumentVersion extends CompanyScopedEntity {

  private static final Set<String> PREVIEWABLE_TYPES =
      Set.of("application/pdf", "image/jpeg", "image/png", "image/webp", "image/gif");

  @Column(name = "document_id", nullable = false)
  private UUID documentId;

  @Column(name = "version_number", nullable = false)
  private int versionNumber;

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
  protected LibraryDocumentVersion() {}

  /** Creates a version record for a library document. */
  @SuppressWarnings("PMD.ExcessiveParameterList")
  public LibraryDocumentVersion(
      UUID groupId,
      UUID companyId,
      UUID documentId,
      int versionNumber,
      String storageBucket,
      String storageKey,
      String originalName,
      String contentType,
      long sizeBytes,
      UUID uploadedBy,
      Instant uploadedAt) {
    super(groupId, companyId);
    this.documentId = documentId;
    this.versionNumber = versionNumber;
    this.storageBucket = storageBucket;
    this.storageKey = storageKey;
    this.originalName = originalName;
    this.contentType = contentType;
    this.sizeBytes = sizeBytes;
    this.uploadedBy = uploadedBy;
    this.uploadedAt = uploadedAt;
  }

  public UUID getDocumentId() {
    return documentId;
  }

  public int getVersionNumber() {
    return versionNumber;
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

  /**
   * Returns whether this file type can be previewed inline in a browser; same list as {@code
   * FileValidator.isPreviewable} (checked by {@code FileValidatorTest}).
   */
  public boolean isPreviewable() {
    return contentType != null && PREVIEWABLE_TYPES.contains(contentType);
  }
}
