package vn.hrmpig.document.internal.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.document.AttachmentFacade;
import vn.hrmpig.document.internal.entity.DocumentAttachment;
import vn.hrmpig.document.internal.repository.DocumentAttachmentRepository;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.CurrentAccess;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;

/** Stores files for other modules: validate, scan, store in S3, record (ADR-0022). */
@Service
class AttachmentService implements AttachmentFacade {

  private final DocumentAttachmentRepository attachments;
  private final FileValidator validator;
  private final VirusScannerPort scanner;
  private final FileStoragePort storage;
  private final OrganizationFacade orgs;
  private final CurrentAccess access;
  private final Clock clock;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  AttachmentService(
      DocumentAttachmentRepository attachments,
      FileValidator validator,
      VirusScannerPort scanner,
      FileStoragePort storage,
      OrganizationFacade orgs,
      CurrentAccess access,
      Clock clock) {
    this.attachments = attachments;
    this.validator = validator;
    this.scanner = scanner;
    this.storage = storage;
    this.orgs = orgs;
    this.access = access;
    this.clock = clock;
  }

  @Override
  @Transactional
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
    UploadSource source = UploadSource.of(bytes);
    FileValidator.ValidatedFile validated = validator.validate(filename, source);
    if (!allowedContentTypes.contains(validated.contentType())) {
      throw new BusinessException(
          DocumentErrorCode.DOC_UNSUPPORTED_TYPE, "File type is not accepted here");
    }
    UploadSteps.scan(scanner, validated.safeFilename(), source);
    String bucket = storage.defaultBucket();
    String key = "attachments/" + companyId + "/" + UUID.randomUUID();
    UploadSteps.put(storage, bucket, key, validated.contentType(), source);
    DocumentAttachment saved =
        attachments.save(
            new DocumentAttachment(
                orgs.groupId(),
                companyId,
                ownerModule,
                bucket,
                key,
                validated.safeFilename(),
                validated.contentType(),
                source.size(),
                caller.accountId(),
                Instant.now(clock)));
    return new StoredAttachment(
        saved.getId(), saved.getOriginalName(), saved.getContentType(), saved.getSizeBytes());
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<AttachmentContent> read(UUID attachmentId) {
    return attachments
        .findById(attachmentId)
        .map(a ->
            new AttachmentContent(
                a.getOriginalName(),
                a.getContentType(),
                storage.get(a.getStorageBucket(), a.getStorageKey())));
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
  @Transactional
  public void delete(UUID attachmentId) {
    attachments
        .findById(attachmentId)
        .ifPresent(a -> {
          attachments.delete(a);
          attachments.flush();
          storage.delete(a.getStorageBucket(), a.getStorageKey());
        });
  }
}
