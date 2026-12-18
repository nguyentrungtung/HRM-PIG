package vn.hrmpig.document.internal.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import vn.hrmpig.document.AttachmentFacade;
import vn.hrmpig.document.internal.entity.DocumentAttachment;
import vn.hrmpig.document.internal.repository.DocumentAttachmentRepository;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.CurrentAccess;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;

/**
 * Stores files for other modules: validate, scan, store in S3, record (ADR-0022). External I/O
 * (ClamAV TCP, Garage S3 HTTP) runs outside DB transactions via {@link FileUploadPipeline} and
 * {@link TransactionTemplate}.
 */
@Service
class AttachmentService implements AttachmentFacade {

  private final DocumentAttachmentRepository attachments;
  private final FileUploadPipeline uploadPipeline;
  private final FileStoragePort storage;
  private final OrganizationFacade orgs;
  private final CurrentAccess access;
  private final TransactionTemplate readOnlyTx;
  private final TransactionTemplate writeTx;
  private final Clock clock;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  AttachmentService(
      DocumentAttachmentRepository attachments,
      FileUploadPipeline uploadPipeline,
      FileStoragePort storage,
      OrganizationFacade orgs,
      CurrentAccess access,
      PlatformTransactionManager txManager,
      Clock clock) {
    this.attachments = attachments;
    this.uploadPipeline = uploadPipeline;
    this.storage = storage;
    this.orgs = orgs;
    this.access = access;
    this.readOnlyTx = new TransactionTemplate(txManager);
    this.readOnlyTx.setReadOnly(true);
    this.writeTx = new TransactionTemplate(txManager);
    this.clock = clock;
  }

  @Override
  public StoredAttachment store(
      UUID companyId,
      String ownerModule,
      String filename,
      byte[] bytes,
      Set<String> allowedContentTypes,
      int maxBytes) {
    final CallerAccess caller =
        access.get().orElseThrow(() -> new AccessDeniedException("Authentication required"));
    if (bytes != null && bytes.length > maxBytes) {
      throw new BusinessException(
          DocumentErrorCode.DOC_FILE_TOO_LARGE, "File exceeds " + maxBytes + " bytes");
    }
    String key = "attachments/" + companyId + "/" + UUID.randomUUID();
    return uploadPipeline.execute(
        filename,
        UploadSource.of(bytes),
        validated -> {
          if (!allowedContentTypes.contains(validated.contentType())) {
            throw new BusinessException(
                DocumentErrorCode.DOC_UNSUPPORTED_TYPE, "File type is not accepted here");
          }
        },
        key,
        uploaded -> {
          DocumentAttachment saved =
              attachments.save(
                  new DocumentAttachment(
                      orgs.groupId(),
                      companyId,
                      ownerModule,
                      uploaded.bucket(),
                      uploaded.key(),
                      uploaded.safeFilename(),
                      uploaded.contentType(),
                      uploaded.sizeBytes(),
                      caller.accountId(),
                      Instant.now(clock)));
          return new StoredAttachment(
              saved.getId(), saved.getOriginalName(), saved.getContentType(), saved.getSizeBytes());
        });
  }

  @Override
  public Optional<AttachmentContent> read(UUID attachmentId) {
    StoredRef ref =
        readOnlyTx.execute(status ->
            attachments
                .findById(attachmentId)
                .map(a ->
                    new StoredRef(
                        a.getStorageBucket(),
                        a.getStorageKey(),
                        a.getOriginalName(),
                        a.getContentType()))
                .orElse(null));
    if (ref == null) {
      return Optional.empty();
    }
    return Optional.of(
        new AttachmentContent(
            ref.originalName(), ref.contentType(), storage.get(ref.bucket(), ref.key())));
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<StoredAttachment> metadata(
      UUID companyId, String ownerModule, UUID attachmentId) {
    return attachments
        .findById(attachmentId)
        .filter(a -> companyId.equals(a.getCompanyId()) && ownerModule.equals(a.getOwnerModule()))
        .map(a ->
            new StoredAttachment(
                a.getId(), a.getOriginalName(), a.getContentType(), a.getSizeBytes()));
  }

  @Override
  public void delete(UUID attachmentId) {
    StorageKey deleted =
        writeTx.execute(status ->
            attachments
                .findById(attachmentId)
                .map(a -> {
                  StorageKey key = new StorageKey(a.getStorageBucket(), a.getStorageKey());
                  attachments.delete(a);
                  attachments.flush();
                  return key;
                })
                .orElse(null));
    if (deleted == null) {
      return;
    }
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
      TransactionSynchronizationManager.registerSynchronization(
          new TransactionSynchronization() {
            @Override
            public void afterCommit() {
              storage.delete(deleted.bucket(), deleted.key());
            }
          });
      return;
    }
    storage.delete(deleted.bucket(), deleted.key());
  }

  private record StoredRef(String bucket, String key, String originalName, String contentType) {}

  private record StorageKey(String bucket, String key) {}
}
