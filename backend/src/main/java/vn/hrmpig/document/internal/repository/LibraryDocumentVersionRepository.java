package vn.hrmpig.document.internal.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.hrmpig.document.internal.entity.LibraryDocumentVersion;

/** Repository for library document versions ({@code doc_library_version}). */
public interface LibraryDocumentVersionRepository
    extends JpaRepository<LibraryDocumentVersion, UUID> {

  /** Lists all versions of a document newest-first. */
  List<LibraryDocumentVersion> findByDocumentIdOrderByVersionNumberDesc(UUID documentId);

  /** Finds a specific version number of a document. */
  Optional<LibraryDocumentVersion> findByDocumentIdAndVersionNumber(
      UUID documentId, int versionNumber);

  /** Counts how many version rows still reference a given S3 object. */
  long countByStorageBucketAndStorageKey(String storageBucket, String storageKey);

  /** Loads all versions across a batch of documents. */
  List<LibraryDocumentVersion> findByDocumentIdIn(Collection<UUID> documentIds);
}
