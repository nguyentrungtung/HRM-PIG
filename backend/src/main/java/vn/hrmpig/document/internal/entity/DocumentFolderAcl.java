package vn.hrmpig.document.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.UUID;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/** Access control entry on a company document folder (BR-24). */
@Entity
@Table(name = "doc_folder_acl")
public class DocumentFolderAcl extends CompanyScopedEntity {

  @Column(name = "folder_id", nullable = false)
  private UUID folderId;

  @Enumerated(EnumType.STRING)
  @Column(name = "target_type", nullable = false, length = 20)
  private FolderAclTargetType targetType;

  @Column(name = "target_id")
  private UUID targetId;

  @Enumerated(EnumType.STRING)
  @Column(name = "permission", nullable = false, length = 20)
  private FolderPermission permission;

  /** JPA constructor. */
  protected DocumentFolderAcl() {}

  /** Creates a folder ACL entry. */
  public DocumentFolderAcl(
      UUID groupId,
      UUID companyId,
      UUID folderId,
      FolderAclTargetType targetType,
      UUID targetId,
      FolderPermission permission) {
    super(groupId, companyId);
    this.folderId = folderId;
    this.targetType = targetType;
    this.targetId = targetId;
    this.permission = permission;
  }

  public UUID getFolderId() {
    return folderId;
  }

  public FolderAclTargetType getTargetType() {
    return targetType;
  }

  public UUID getTargetId() {
    return targetId;
  }

  public FolderPermission getPermission() {
    return permission;
  }
}
