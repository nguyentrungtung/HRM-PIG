package vn.hrmpig.document.internal.service;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;
import vn.hrmpig.document.internal.dto.DownloadUrlResponse;
import vn.hrmpig.document.internal.dto.LibraryDocumentResponse;
import vn.hrmpig.document.internal.dto.LibraryVersionResponse;
import vn.hrmpig.document.internal.entity.DocumentFolder;
import vn.hrmpig.document.internal.entity.DocumentFolderAcl;
import vn.hrmpig.document.internal.entity.FolderPermission;
import vn.hrmpig.document.internal.entity.LibraryDocument;
import vn.hrmpig.document.internal.entity.LibraryDocumentVersion;
import vn.hrmpig.document.internal.repository.DocumentFolderAclRepository;
import vn.hrmpig.document.internal.repository.DocumentFolderRepository;
import vn.hrmpig.document.internal.repository.LibraryDocumentRepository;
import vn.hrmpig.document.internal.repository.LibraryDocumentVersionRepository;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.CurrentAccess;
import vn.hrmpig.shared.BusinessException;

/**
 * Manages company library documents, versioning, preview/download, and search (US-26, US-27, BR-22,
 * BR-24). External I/O (ClamAV TCP, Garage S3 HTTP) runs outside DB transactions.
 */
@Service
public class LibraryDocumentService {

  private final LibraryDocumentRepository documents;
  private final LibraryDocumentVersionRepository versions;
  private final DocumentFolderRepository folders;
  private final DocumentFolderAclRepository acls;
  private final DocumentFolderService folderService;
  private final FolderAccessResolver resolver;
  private final CurrentAccess currentAccess;
  private final FileValidator validator;
  private final VirusScannerPort scanner;
  private final FileStoragePort storage;
  private final TransactionTemplate tx;
  private final Clock clock;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  LibraryDocumentService(
      LibraryDocumentRepository documents,
      LibraryDocumentVersionRepository versions,
      DocumentFolderRepository folders,
      DocumentFolderAclRepository acls,
      DocumentFolderService folderService,
      FolderAccessResolver resolver,
      CurrentAccess currentAccess,
      FileValidator validator,
      VirusScannerPort scanner,
      FileStoragePort storage,
      TransactionTemplate tx,
      Clock clock) {
    this.documents = documents;
    this.versions = versions;
    this.folders = folders;
    this.acls = acls;
    this.folderService = folderService;
    this.resolver = resolver;
    this.currentAccess = currentAccess;
    this.validator = validator;
    this.scanner = scanner;
    this.storage = storage;
    this.tx = tx;
    this.clock = clock;
  }

  /** Lists active documents in {@code folderId}; requires {@code VIEW}. */
  @Transactional(readOnly = true)
  public List<LibraryDocumentResponse> listInFolder(UUID folderId, String query) {
    DocumentFolder folder =
        folderService.requireFolderWithPermission(folderId, FolderPermission.VIEW);
    String trimmed = query == null ? "" : query.trim().toLowerCase();
    List<LibraryDocument> list =
        documents.findByFolderIdAndDeletedAtIsNullOrderByUpdatedAtDesc(folderId).stream()
            .filter(d -> trimmed.isEmpty() || d.getName().toLowerCase().contains(trimmed))
            .toList();
    Map<UUID, LibraryDocumentVersion> latestMap = latestVersionsByDoc(list);
    return list.stream()
        .map(d -> toResponse(d, folder.getName(), latestMap.get(d.getId())))
        .toList();
  }

  /**
   * Searches active documents in {@code companyId} across folders where caller has {@code VIEW}.
   */
  @Transactional(readOnly = true)
  public List<LibraryDocumentResponse> searchInCompany(UUID companyId, String query) {
    CallerAccess caller = requireCaller();
    String q = query == null ? "" : query.trim();
    if (q.isEmpty()) {
      return List.of();
    }
    List<DocumentFolder> companyFolders = folders.findByCompanyIdOrderByNameAsc(companyId);
    Map<UUID, DocumentFolder> byId = FolderAccessResolver.indexById(companyFolders);
    Map<UUID, List<DocumentFolderAcl>> aclMap =
        FolderAccessResolver.groupAcls(acls.findByFolderIdIn(byId.keySet()));
    FolderAccessResolver.CallerPrincipals principals = resolver.principals(caller, companyId);
    Set<UUID> visibleFolderIds = new java.util.HashSet<>();
    for (DocumentFolder f : companyFolders) {
      if (resolver.resolve(f.getId(), principals, byId, aclMap).isPresent()) {
        visibleFolderIds.add(f.getId());
      }
    }
    List<LibraryDocument> matched =
        documents
            .findByCompanyIdAndDeletedAtIsNullAndNameContainingIgnoreCaseOrderByUpdatedAtDesc(
                companyId, q)
            .stream()
            .filter(d -> visibleFolderIds.contains(d.getFolderId()))
            .toList();
    Map<UUID, LibraryDocumentVersion> latestMap = latestVersionsByDoc(matched);
    return matched.stream()
        .map(d -> toResponse(d, byId.get(d.getFolderId()).getName(), latestMap.get(d.getId())))
        .toList();
  }

  /**
   * Uploads a file to {@code folderId} (creates v1 or bumps version if active document with same
   * name exists). Requires {@code UPLOAD}.
   */
  public LibraryDocumentResponse upload(UUID folderId, MultipartFile file) {
    final CallerAccess caller = requireCaller();
    final DocumentFolder folder =
        tx.execute(
            status -> folderService.requireFolderWithPermission(folderId, FolderPermission.UPLOAD));
    if (file == null || file.isEmpty()) {
      throw new BusinessException(DocumentErrorCode.DOC_EMPTY_FILE, "Uploaded file is required");
    }
    byte[] bytes;
    try {
      bytes = file.getBytes();
    } catch (IOException ex) {
      throw new BusinessException(DocumentErrorCode.DOC_EMPTY_FILE, "Could not read uploaded file");
    }
    FileValidator.ValidatedFile validated = validator.validate(file.getOriginalFilename(), bytes);
    scanner.scan(validated.safeFilename(), bytes);

    String bucket = storage.defaultBucket();
    String key = "library/" + folder.getCompanyId() + "/" + folderId + "/" + UUID.randomUUID();
    storage.put(bucket, key, validated.contentType(), bytes);

    try {
      return tx.execute(status -> {
        LibraryDocument doc =
            documents
                .findByFolderIdAndNameIgnoreCaseAndDeletedAtIsNull(
                    folderId, validated.safeFilename())
                .orElse(null);
        int ver;
        if (doc == null) {
          doc =
              documents.save(
                  new LibraryDocument(
                      folder.getGroupId(),
                      folder.getCompanyId(),
                      folderId,
                      validated.safeFilename()));
          ver = 1;
        } else {
          ver = doc.bumpVersion();
          doc = documents.save(doc);
        }
        LibraryDocumentVersion savedVer =
            versions.save(
                new LibraryDocumentVersion(
                    folder.getGroupId(),
                    folder.getCompanyId(),
                    doc.getId(),
                    ver,
                    bucket,
                    key,
                    validated.safeFilename(),
                    validated.contentType(),
                    bytes.length,
                    caller.accountId(),
                    Instant.now(clock)));
        return toResponse(doc, folder.getName(), savedVer);
      });
    } catch (RuntimeException ex) {
      storage.delete(bucket, key);
      throw ex;
    }
  }

  /** Lists all versions of an active document; requires {@code VIEW}. */
  @Transactional(readOnly = true)
  public List<LibraryVersionResponse> versions(UUID documentId) {
    LibraryDocument doc = requireActiveDocument(documentId, FolderPermission.VIEW);
    return versions.findByDocumentIdOrderByVersionNumberDesc(doc.getId()).stream()
        .map(LibraryDocumentService::toVersionResponse)
        .toList();
  }

  /** Restores an older version by creating a new version pointing to its immutable S3 object. */
  @Transactional
  public LibraryDocumentResponse restoreVersion(UUID documentId, int versionNumber) {
    CallerAccess caller = requireCaller();
    LibraryDocument doc = requireActiveDocument(documentId, FolderPermission.UPLOAD);
    DocumentFolder folder =
        folders
            .findById(doc.getFolderId())
            .orElseThrow(() ->
                new BusinessException(DocumentErrorCode.DOC_FOLDER_NOT_FOUND, "Folder not found"));
    LibraryDocumentVersion source =
        versions
            .findByDocumentIdAndVersionNumber(doc.getId(), versionNumber)
            .orElseThrow(() ->
                new BusinessException(
                    DocumentErrorCode.DOC_VERSION_NOT_FOUND, "Version not found"));

    int nextVer = doc.bumpVersion();
    doc = documents.save(doc);
    LibraryDocumentVersion restored =
        versions.save(
            new LibraryDocumentVersion(
                doc.getGroupId(),
                doc.getCompanyId(),
                doc.getId(),
                nextVer,
                source.getStorageBucket(),
                source.getStorageKey(),
                source.getOriginalName(),
                source.getContentType(),
                source.getSizeBytes(),
                caller.accountId(),
                Instant.now(clock)));
    return toResponse(doc, folder.getName(), restored);
  }

  /** Returns presigned URL or proxy content path for a document (latest or specific version). */
  public DownloadUrlResponse downloadUrl(UUID documentId, Integer versionNumber) {
    LibraryDocumentVersion ver =
        tx.execute(status -> resolveReadableVersion(documentId, versionNumber));
    String suffix = versionNumber == null ? "" : "?version=" + ver.getVersionNumber();
    var presigned =
        storage.presignedGetUrl(
            ver.getStorageBucket(),
            ver.getStorageKey(),
            ver.getOriginalName(),
            ver.getContentType());
    String url = presigned.orElse("/api/v1/library-documents/" + documentId + "/content" + suffix);
    return new DownloadUrlResponse(
        url,
        presigned.isPresent(),
        ver.isPreviewable(),
        ver.getContentType(),
        ver.getOriginalName());
  }

  /** Streams raw bytes for a library document version. */
  public EmployeeDocumentService.FileContent content(UUID documentId, Integer versionNumber) {
    LibraryDocumentVersion ver =
        tx.execute(status -> resolveReadableVersion(documentId, versionNumber));
    byte[] bytes = storage.get(ver.getStorageBucket(), ver.getStorageKey());
    return new EmployeeDocumentService.FileContent(
        ver.getOriginalName(), ver.getContentType(), ver.isPreviewable(), bytes);
  }

  private LibraryDocumentVersion resolveReadableVersion(UUID documentId, Integer versionNumber) {
    LibraryDocument doc = requireActiveDocument(documentId, FolderPermission.VIEW);
    int targetVer = versionNumber == null ? doc.getCurrentVersion() : versionNumber;
    return versions
        .findByDocumentIdAndVersionNumber(doc.getId(), targetVer)
        .orElseThrow(() ->
            new BusinessException(DocumentErrorCode.DOC_VERSION_NOT_FOUND, "Version not found"));
  }

  private LibraryDocument requireActiveDocument(UUID documentId, FolderPermission required) {
    LibraryDocument doc =
        documents
            .findById(documentId)
            .orElseThrow(() ->
                new BusinessException(
                    DocumentErrorCode.DOC_NOT_FOUND, "Library document not found"));
    if (doc.getDeletedAt() != null) {
      throw new BusinessException(DocumentErrorCode.DOC_NOT_FOUND, "Document is in trash");
    }
    folderService.requireFolderWithPermission(doc.getFolderId(), required);
    return doc;
  }

  private Map<UUID, LibraryDocumentVersion> latestVersionsByDoc(List<LibraryDocument> docs) {
    if (docs.isEmpty()) {
      return Map.of();
    }
    Map<UUID, Integer> currentByDoc = new HashMap<>();
    for (LibraryDocument d : docs) {
      currentByDoc.put(d.getId(), d.getCurrentVersion());
    }
    Map<UUID, LibraryDocumentVersion> result = new HashMap<>();
    for (LibraryDocumentVersion v : versions.findByDocumentIdIn(currentByDoc.keySet())) {
      Integer targetVer = currentByDoc.get(v.getDocumentId());
      if (targetVer != null && v.getVersionNumber() == targetVer) {
        result.put(v.getDocumentId(), v);
      }
    }
    return result;
  }

  private static LibraryDocumentResponse toResponse(
      LibraryDocument doc, String folderName, LibraryDocumentVersion ver) {
    return new LibraryDocumentResponse(
        doc.getId(),
        doc.getCompanyId(),
        doc.getFolderId(),
        folderName,
        doc.getName(),
        doc.getCurrentVersion(),
        ver == null ? "application/octet-stream" : ver.getContentType(),
        ver == null ? 0L : ver.getSizeBytes(),
        ver != null && ver.isPreviewable(),
        ver == null ? doc.getCreatedBy() : ver.getUploadedBy(),
        ver == null ? doc.getUpdatedAt() : ver.getUploadedAt(),
        doc.getDeletedAt());
  }

  private static LibraryVersionResponse toVersionResponse(LibraryDocumentVersion v) {
    return new LibraryVersionResponse(
        v.getId(),
        v.getDocumentId(),
        v.getVersionNumber(),
        v.getOriginalName(),
        v.getContentType(),
        v.getSizeBytes(),
        v.isPreviewable(),
        v.getUploadedBy(),
        v.getUploadedAt());
  }

  private CallerAccess requireCaller() {
    return currentAccess
        .get()
        .orElseThrow(() -> new AccessDeniedException("Authentication required"));
  }
}
