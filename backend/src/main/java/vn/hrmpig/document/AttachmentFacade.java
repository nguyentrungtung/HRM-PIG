package vn.hrmpig.document;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Files that other modules own, such as asset photos and advance receipts (ADR-0022). The file is
 * type-checked by its bytes, virus-scanned (fail-closed) and stored in Garage S3. The calling
 * module decides who may read it; row-level security keeps it inside its company.
 */
public interface AttachmentFacade {

  /**
   * Validates, scans and stores a file.
   *
   * @param companyId company the file belongs to
   * @param ownerModule module that owns the file, e.g. {@code asset}
   * @param filename original file name
   * @param bytes file content
   * @param allowedContentTypes MIME types accepted, e.g. {@code image/png}
   * @param maxBytes largest accepted size
   * @return the stored file
   * @throws vn.hrmpig.shared.BusinessException DOC_EMPTY_FILE, DOC_FILE_TOO_LARGE,
   *     DOC_UNSUPPORTED_TYPE, DOC_VIRUS_DETECTED or DOC_VIRUS_SCAN_UNAVAILABLE
   */
  StoredAttachment store(
      UUID companyId,
      String ownerModule,
      String filename,
      byte[] bytes,
      Set<String> allowedContentTypes,
      int maxBytes);

  /**
   * Reads a stored file.
   *
   * @param attachmentId the file
   * @return its name, type and bytes, or empty when it does not exist or lies outside the caller's
   *     companies
   */
  Optional<AttachmentContent> read(UUID attachmentId);

  /**
   * Reads stored attachment metadata without fetching file bytes from object storage; verifies both
   * {@code companyId} and {@code ownerModule} to prevent cross-module / cross-tenant reuse.
   */
  Optional<StoredAttachment> metadata(UUID companyId, String ownerModule, UUID attachmentId);

  /**
   * Deletes a stored file; does nothing when it does not exist.
   *
   * @param attachmentId the file
   */
  void delete(UUID attachmentId);

  /** A stored file. */
  record StoredAttachment(UUID id, String originalName, String contentType, long sizeBytes) {}

  /** Content of a stored file. */
  record AttachmentContent(String filename, String contentType, byte[] bytes) {}
}
