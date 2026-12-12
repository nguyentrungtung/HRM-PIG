package vn.hrmpig.document.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/** Employee document metadata stored in PostgreSQL; binary content lives in Garage S3. */
@Entity
@Table(name = "doc_file")
public class DocumentFile extends CompanyScopedEntity {

  @Column(name = "employee_id", nullable = false)
  private UUID employeeId;

  @Column(name = "doc_type_id", nullable = false)
  private UUID docTypeId;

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

  @Column(name = "issued_date")
  private LocalDate issuedDate;

  @Column(name = "expires_at")
  private LocalDate expiresAt;

  @Column(name = "note", length = 1000)
  private String note;

  @Column(name = "uploaded_by", nullable = false)
  private UUID uploadedBy;

  @Column(name = "uploaded_at", nullable = false)
  private Instant uploadedAt;

  @Column(name = "expiry_notified_at")
  private Instant expiryNotifiedAt;

  /** JPA constructor. */
  protected DocumentFile() {}

  /** Creates a new employee document metadata record. */
  @SuppressWarnings("PMD.ExcessiveParameterList")
  public DocumentFile(
      UUID groupId,
      UUID companyId,
      UUID employeeId,
      UUID docTypeId,
      String storageBucket,
      String storageKey,
      String originalName,
      String contentType,
      long sizeBytes,
      LocalDate issuedDate,
      LocalDate expiresAt,
      String note,
      UUID uploadedBy,
      Instant uploadedAt) {
    super(groupId, companyId);
    this.employeeId = employeeId;
    this.docTypeId = docTypeId;
    this.storageBucket = storageBucket;
    this.storageKey = storageKey;
    this.originalName = originalName;
    this.contentType = contentType;
    this.sizeBytes = sizeBytes;
    this.issuedDate = issuedDate;
    this.expiresAt = expiresAt;
    this.note = note;
    this.uploadedBy = uploadedBy;
    this.uploadedAt = uploadedAt;
  }

  public UUID getEmployeeId() {
    return employeeId;
  }

  public UUID getDocTypeId() {
    return docTypeId;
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

  public LocalDate getIssuedDate() {
    return issuedDate;
  }

  public LocalDate getExpiresAt() {
    return expiresAt;
  }

  public String getNote() {
    return note;
  }

  public UUID getUploadedBy() {
    return uploadedBy;
  }

  public Instant getUploadedAt() {
    return uploadedAt;
  }

  public Instant getExpiryNotifiedAt() {
    return expiryNotifiedAt;
  }

  /** Records when an expiry reminder was sent for this document. */
  public void markExpiryNotified(Instant at) {
    this.expiryNotifiedAt = at;
  }
}
