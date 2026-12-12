package vn.hrmpig.document.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/** Company document library folder (THU_MUC, US-26, BR-24). */
@Entity
@Table(name = "doc_folder")
public class DocumentFolder extends CompanyScopedEntity {

  @Column(name = "parent_id")
  private UUID parentId;

  @Column(name = "name", nullable = false, length = 120)
  private String name;

  @Column(name = "inherit_parent", nullable = false)
  private boolean inheritParent = true;

  /** JPA constructor. */
  protected DocumentFolder() {}

  /** Creates a folder inside a company library. */
  public DocumentFolder(
      UUID groupId, UUID companyId, UUID parentId, String name, boolean inheritParent) {
    super(groupId, companyId);
    this.parentId = parentId;
    this.name = name;
    this.inheritParent = inheritParent;
  }

  public UUID getParentId() {
    return parentId;
  }

  public String getName() {
    return name;
  }

  public boolean isInheritParent() {
    return inheritParent;
  }

  /** Renames or moves the folder. */
  public void renameAndMove(String name, UUID parentId) {
    this.name = name;
    this.parentId = parentId;
  }

  /** Updates whether this folder inherits ACLs from its parent. */
  public void setInheritParent(boolean inheritParent) {
    this.inheritParent = inheritParent;
  }
}
