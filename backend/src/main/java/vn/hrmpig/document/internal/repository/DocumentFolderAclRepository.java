package vn.hrmpig.document.internal.repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.hrmpig.document.internal.entity.DocumentFolderAcl;

/** Repository for folder access control entries ({@code doc_folder_acl}). */
public interface DocumentFolderAclRepository extends JpaRepository<DocumentFolderAcl, UUID> {

  /** Lists ACLs of one folder. */
  List<DocumentFolderAcl> findByFolderId(UUID folderId);

  /** Lists ACLs across multiple folders. */
  List<DocumentFolderAcl> findByFolderIdIn(Collection<UUID> folderIds);

  /** Deletes all ACLs of one folder. */
  void deleteByFolderId(UUID folderId);
}
