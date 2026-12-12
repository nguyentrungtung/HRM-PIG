package vn.hrmpig.document.internal.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.hrmpig.document.internal.entity.LibraryDocument;

/** Repository for company library documents ({@code doc_library_document}). */
public interface LibraryDocumentRepository extends JpaRepository<LibraryDocument, UUID> {

  /** Lists active documents in a folder newest-first. */
  List<LibraryDocument> findByFolderIdAndDeletedAtIsNullOrderByUpdatedAtDesc(UUID folderId);

  /** Finds an active document with matching name (case-insensitive) in a folder. */
  Optional<LibraryDocument> findByFolderIdAndNameIgnoreCaseAndDeletedAtIsNull(
      UUID folderId, String name);

  /** Searches active documents in a company by name substring. */
  List<LibraryDocument>
      findByCompanyIdAndDeletedAtIsNullAndNameContainingIgnoreCaseOrderByUpdatedAtDesc(
          UUID companyId, String name);

  /** Lists trashed documents in a company newest-deleted first. */
  List<LibraryDocument> findByCompanyIdAndDeletedAtIsNotNullOrderByDeletedAtDesc(UUID companyId);

  /** Finds trashed documents whose deletion timestamp is older than {@code cutoff}. */
  List<LibraryDocument> findByDeletedAtIsNotNullAndDeletedAtBefore(Instant cutoff);

  /** Returns true if any document (active or trashed) references {@code folderId}. */
  boolean existsByFolderId(UUID folderId);
}
