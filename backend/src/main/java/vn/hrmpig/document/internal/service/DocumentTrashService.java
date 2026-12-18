package vn.hrmpig.document.internal.service;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import vn.hrmpig.document.internal.dto.LibraryDocumentResponse;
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
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.tenant.CurrentTenant;
import vn.hrmpig.shared.tenant.TenantContext;

/** Manages 30-day trash soft-delete, restore, and scheduled purge for library documents (BR-24). */
@Service
public class DocumentTrashService {

  static final int TRASH_RETENTION_DAYS = 30;

  private final LibraryDocumentRepository documents;
  private final LibraryDocumentVersionRepository versions;
  private final DocumentFolderRepository folders;
  private final DocumentFolderAclRepository acls;
  private final DocumentFolderService folderService;
  private final FolderAccessResolver resolver;
  private final CurrentAccess currentAccess;
  private final OrganizationFacade orgs;
  private final CurrentTenant tenant;
  private final FileStoragePort storage;
  private final TransactionTemplate tx;
  private final Clock clock;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  DocumentTrashService(
      LibraryDocumentRepository documents,
      LibraryDocumentVersionRepository versions,
      DocumentFolderRepository folders,
      DocumentFolderAclRepository acls,
      DocumentFolderService folderService,
      FolderAccessResolver resolver,
      CurrentAccess currentAccess,
      OrganizationFacade orgs,
      CurrentTenant tenant,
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
    this.orgs = orgs;
    this.tenant = tenant;
    this.storage = storage;
    this.tx = tx;
    this.clock = clock;
  }

  /** Lists trashed documents in {@code companyId} for folders where caller holds {@code MANAGE}. */
  @Transactional(readOnly = true)
  public List<LibraryDocumentResponse> listTrash(UUID companyId) {
    CallerAccess caller =
        currentAccess.get().orElseThrow(() -> new AccessDeniedException("Authentication required"));
    List<DocumentFolder> companyFolders = folders.findByCompanyIdOrderByNameAsc(companyId);
    Map<UUID, DocumentFolder> byId = FolderAccessResolver.indexById(companyFolders);
    Map<UUID, List<DocumentFolderAcl>> aclMap =
        FolderAccessResolver.groupAcls(acls.findByFolderIdIn(byId.keySet()));
    FolderAccessResolver.CallerPrincipals principals = resolver.principals(caller, companyId);

    Set<UUID> manageableFolders = new HashSet<>();
    for (DocumentFolder f : companyFolders) {
      if (resolver
          .resolve(f.getId(), principals, byId, aclMap)
          .map(p -> p.includes(FolderPermission.MANAGE))
          .orElse(false)) {
        manageableFolders.add(f.getId());
      }
    }

    List<LibraryDocument> trashed =
        documents.findByCompanyIdAndDeletedAtIsNotNullOrderByDeletedAtDesc(companyId).stream()
            .filter(d -> manageableFolders.contains(d.getFolderId()))
            .toList();
    Map<UUID, LibraryDocumentVersion> latestMap = latestVersionsByDoc(trashed);
    return trashed.stream()
        .map(d -> toTrashResponse(d, byId.get(d.getFolderId()).getName(), latestMap.get(d.getId())))
        .toList();
  }

  /** Moves an active document to the 30-day trash; requires {@code MANAGE}. */
  @Transactional
  public void moveToTrash(UUID documentId) {
    CallerAccess caller =
        currentAccess.get().orElseThrow(() -> new AccessDeniedException("Authentication required"));
    LibraryDocument doc = requireDoc(documentId);
    if (doc.getDeletedAt() != null) {
      throw new BusinessException(
          DocumentErrorCode.DOC_ALREADY_IN_TRASH, "Document is already in trash");
    }
    folderService.requireFolderWithPermission(doc.getFolderId(), FolderPermission.MANAGE);
    doc.moveToTrash(Instant.now(clock), caller.accountId());
    documents.save(doc);
  }

  /** Restores a document from trash back to its original folder; requires {@code MANAGE}. */
  @Transactional
  public LibraryDocumentResponse restoreFromTrash(UUID documentId) {
    LibraryDocument doc = requireDoc(documentId);
    if (doc.getDeletedAt() == null) {
      throw new BusinessException(DocumentErrorCode.DOC_NOT_IN_TRASH, "Document is not in trash");
    }
    DocumentFolder folder =
        folderService.requireFolderWithPermission(doc.getFolderId(), FolderPermission.MANAGE);
    if (documents
        .findByFolderIdAndNameIgnoreCaseAndDeletedAtIsNull(doc.getFolderId(), doc.getName())
        .isPresent()) {
      throw new BusinessException(
          DocumentErrorCode.DOC_FOLDER_EXISTS,
          "An active document with the same name already exists in the folder");
    }
    doc.restoreFromTrash();
    LibraryDocument saved = documents.save(doc);
    LibraryDocumentVersion latest =
        versions
            .findByDocumentIdAndVersionNumber(saved.getId(), saved.getCurrentVersion())
            .orElse(null);
    return toTrashResponse(saved, folder.getName(), latest);
  }

  /**
   * Permanently deletes a trashed document and unreferenced S3 objects; requires {@code MANAGE}.
   */
  public void purgeNow(UUID documentId) {
    List<StorageRef> refsToDelete =
        tx.execute(status -> {
          LibraryDocument doc = requireDoc(documentId);
          if (doc.getDeletedAt() == null) {
            throw new BusinessException(
                DocumentErrorCode.DOC_NOT_IN_TRASH, "Document must be in trash before purge");
          }
          folderService.requireFolderWithPermission(doc.getFolderId(), FolderPermission.MANAGE);
          return deleteDocumentAndCollectOrphanRefs(doc);
        });
    deleteUnreferencedS3Objects(refsToDelete);
  }

  /** Daily scheduled job (02:30 Vietnam time) under ShedLock purging trash older than 30 days. */
  @Scheduled(cron = "${app.document.trash-purge-cron:0 30 2 * * *}", zone = "Asia/Ho_Chi_Minh")
  @SchedulerLock(name = "document:trash-purge", lockAtMostFor = "PT10M", lockAtLeastFor = "PT10S")
  public void scheduledPurge() {
    purgeExpiredTrash(Instant.now(clock));
  }

  /** Purges all documents whose {@code deletedAt} is older than 30 days before {@code now}. */
  public int purgeExpiredTrash(Instant now) {
    Instant cutoff = now.minus(TRASH_RETENTION_DAYS, ChronoUnit.DAYS);
    List<StorageRef> refsToDelete = new ArrayList<>();
    Integer count =
        tenant.callAs(
            TenantContext.wholeGroup(orgs.groupId()),
            () ->
                tx.execute(status -> {
                  List<LibraryDocument> expired =
                      documents.findByDeletedAtIsNotNullAndDeletedAtBefore(cutoff);
                  for (LibraryDocument doc : expired) {
                    refsToDelete.addAll(deleteDocumentAndCollectOrphanRefs(doc));
                  }
                  return expired.size();
                }));
    deleteUnreferencedS3Objects(refsToDelete);
    return count == null ? 0 : count;
  }

  private List<StorageRef> deleteDocumentAndCollectOrphanRefs(LibraryDocument doc) {
    List<LibraryDocumentVersion> docVersions =
        versions.findByDocumentIdOrderByVersionNumberDesc(doc.getId());
    List<StorageRef> candidates =
        docVersions.stream()
            .map(v -> new StorageRef(v.getStorageBucket(), v.getStorageKey()))
            .distinct()
            .toList();
    documents.delete(doc);
    documents.flush();
    List<StorageRef> orphans = new ArrayList<>();
    for (StorageRef ref : candidates) {
      if (versions.countByStorageBucketAndStorageKey(ref.bucket(), ref.key()) == 0) {
        orphans.add(ref);
      }
    }
    return orphans;
  }

  private void deleteUnreferencedS3Objects(List<StorageRef> refs) {
    if (refs == null) {
      return;
    }
    for (StorageRef ref : refs) {
      storage.delete(ref.bucket(), ref.key());
    }
  }

  private LibraryDocument requireDoc(UUID documentId) {
    return documents
        .findById(documentId)
        .orElseThrow(() ->
            new BusinessException(DocumentErrorCode.DOC_NOT_FOUND, "Library document not found"));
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

  private static LibraryDocumentResponse toTrashResponse(
      LibraryDocument doc, String folderName, LibraryDocumentVersion latest) {
    return new LibraryDocumentResponse(
        doc.getId(),
        doc.getCompanyId(),
        doc.getFolderId(),
        folderName,
        doc.getName(),
        doc.getCurrentVersion(),
        latest == null ? "application/octet-stream" : latest.getContentType(),
        latest == null ? 0L : latest.getSizeBytes(),
        latest != null && latest.isPreviewable(),
        latest == null ? doc.getCreatedBy() : latest.getUploadedBy(),
        latest == null ? doc.getUpdatedAt() : latest.getUploadedAt(),
        doc.getDeletedAt());
  }

  private record StorageRef(String bucket, String key) {}
}
