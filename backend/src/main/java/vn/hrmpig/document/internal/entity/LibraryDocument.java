package vn.hrmpig.document.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/** Company library document with version counter and 30-day soft-delete trash (US-27, BR-24). */
@Entity
@Table(name = "doc_library_document")
public class LibraryDocument extends CompanyScopedEntity {

  @Column(name = "folder_id", nullable = false)
  private UUID folderId;

  @Column(name = "name", nullable = false, length = 255)
  private String name;

  @Column(name = "current_version", nullable = false)
  private int currentVersion = 1;

  @Column(name = "deleted_at")
  private Instant deletedAt;

  @Column(name = "deleted_by")
  private UUID deletedBy;

  /** JPA constructor. */
  protected LibraryDocument() {}

  /** Creates an active library document at version 1. */
  public LibraryDocument(UUID groupId, UUID companyId, UUID folderId, String name) {
    super(groupId, companyId);
    this.folderId = folderId;
    this.name = name;
    this.currentVersion = 1;
  }

  public UUID getFolderId() {
    return folderId;
  }

  public String getName() {
    return name;
  }

  public int getCurrentVersion() {
    return currentVersion;
  }

  public Instant getDeletedAt() {
    return deletedAt;
  }

  public UUID getDeletedBy() {
    return deletedBy;
  }

  /** Increments and returns the next version number. */
  public int bumpVersion() {
    this.currentVersion += 1;
    return this.currentVersion;
  }

  /** Moves the document to the 30-day trash. */
  public void moveToTrash(Instant when, UUID byAccountId) {
    this.deletedAt = when;
    this.deletedBy = byAccountId;
  }

  /** Restores the document from trash to its folder. */
  public void restoreFromTrash() {
    this.deletedAt = null;
    this.deletedBy = null;
  }
}
