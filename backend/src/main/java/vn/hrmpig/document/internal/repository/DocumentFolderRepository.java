package vn.hrmpig.document.internal.repository;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.hrmpig.document.internal.entity.DocumentFolder;

/** Repository for company document folders ({@code doc_folder}). */
public interface DocumentFolderRepository extends JpaRepository<DocumentFolder, UUID> {

  /** Lists all folders of a company ordered by name. */
  List<DocumentFolder> findByCompanyIdOrderByNameAsc(UUID companyId);

  /** Checks duplicate root folder name inside a company. */
  boolean existsByCompanyIdAndParentIdIsNullAndNameIgnoreCase(UUID companyId, String name);

  /** Checks duplicate child folder name inside a parent folder. */
  boolean existsByCompanyIdAndParentIdAndNameIgnoreCase(UUID companyId, UUID parentId, String name);

  /** Checks duplicate root folder name excluding {@code id}. */
  boolean existsByCompanyIdAndParentIdIsNullAndNameIgnoreCaseAndIdNot(
      UUID companyId, String name, UUID id);

  /** Checks duplicate child folder name excluding {@code id}. */
  boolean existsByCompanyIdAndParentIdAndNameIgnoreCaseAndIdNot(
      UUID companyId, UUID parentId, String name, UUID id);

  /** Returns true if any child folder references {@code parentId}. */
  boolean existsByParentId(UUID parentId);
}
