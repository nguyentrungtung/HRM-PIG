package vn.hrmpig.document.internal.service;

import java.io.InputStream;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;
import vn.hrmpig.audit.AuditAction;
import vn.hrmpig.document.EmployeeScopeLookup;
import vn.hrmpig.document.internal.dto.DownloadUrlResponse;
import vn.hrmpig.document.internal.dto.EmployeeDocumentResponse;
import vn.hrmpig.document.internal.entity.DocumentFile;
import vn.hrmpig.document.internal.entity.DocumentType;
import vn.hrmpig.document.internal.repository.DocumentFileRepository;
import vn.hrmpig.document.internal.repository.DocumentTypeRepository;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.shared.BusinessException;

/**
 * Manages employee document upload, preview/download, deletion, and audit logging (US-24). External
 * I/O (ClamAV TCP, Garage S3 HTTP) runs outside database transactions.
 */
@Service
public class EmployeeDocumentService {

  private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

  private final DocumentFileRepository files;
  private final DocumentTypeRepository types;
  private final DocumentAccessGuard guard;
  private final FileValidator validator;
  private final VirusScannerPort scanner;
  private final FileStoragePort storage;
  private final DocumentProperties properties;
  private final TransactionTemplate tx;
  private final Clock clock;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  EmployeeDocumentService(
      DocumentFileRepository files,
      DocumentTypeRepository types,
      DocumentAccessGuard guard,
      FileValidator validator,
      VirusScannerPort scanner,
      FileStoragePort storage,
      DocumentProperties properties,
      TransactionTemplate tx,
      Clock clock) {
    this.files = files;
    this.types = types;
    this.guard = guard;
    this.validator = validator;
    this.scanner = scanner;
    this.storage = storage;
    this.properties = properties;
    this.tx = tx;
    this.clock = clock;
  }

  /** Lists documents of an employee visible to the caller, optionally filtered by type. */
  @Transactional(readOnly = true)
  public List<EmployeeDocumentResponse> listForEmployee(UUID employeeId, UUID docTypeId) {
    CallerAccess caller = guard.requireCaller();
    EmployeeScopeLookup.EmployeeScope emp =
        guard.requireEmployeeAccess(caller, employeeId, Action.VIEW);
    List<DocumentFile> rows =
        docTypeId == null
            ? files.findByCompanyIdAndEmployeeIdOrderByUploadedAtDesc(emp.companyId(), employeeId)
            : files.findByCompanyIdAndEmployeeIdAndDocTypeIdOrderByUploadedAtDesc(
                emp.companyId(), employeeId, docTypeId);
    Map<UUID, DocumentType> typeMap =
        types.findByCompanyIdOrderByNameAsc(emp.companyId()).stream()
            .collect(Collectors.toMap(DocumentType::getId, Function.identity()));
    LocalDate today = LocalDate.now(clock.withZone(ZONE));
    return rows.stream()
        .map(row -> toResponse(row, typeMap.get(row.getDocTypeId()), caller, emp, today))
        .toList();
  }

  /** Validates, virus-scans, stores in Garage S3, and saves metadata for an employee document. */
  public EmployeeDocumentResponse upload(
      UUID employeeId,
      UUID docTypeId,
      MultipartFile multipart,
      LocalDate issuedDate,
      LocalDate expiresAt,
      String note) {
    CallerAccess caller = guard.requireCaller();
    UploadPrecheck precheck =
        tx.execute(status -> {
          EmployeeScopeLookup.EmployeeScope emp =
              guard.requireEmployeeAccess(caller, employeeId, Action.CREATE);
          DocumentType docType = resolveUploadType(caller, emp.companyId(), docTypeId);
          validateDates(docType, issuedDate, expiresAt);
          return new UploadPrecheck(emp, docType);
        });
    UploadSource source = sourceOf(multipart);
    FileValidator.ValidatedFile validated =
        validator.validate(multipart.getOriginalFilename(), source);
    UploadSteps.scan(scanner, validated.safeFilename(), source);

    String bucket = storage.defaultBucket();
    String key = precheck.emp().companyId() + "/" + UUID.randomUUID();
    UploadSteps.put(storage, bucket, key, validated.contentType(), source);

    String cleanNote = note == null || note.isBlank() ? null : note.trim();
    DocumentFile candidate =
        new DocumentFile(
            precheck.emp().groupId(),
            precheck.emp().companyId(),
            precheck.emp().id(),
            precheck.docType().getId(),
            bucket,
            key,
            validated.safeFilename(),
            validated.contentType(),
            source.size(),
            issuedDate,
            expiresAt,
            cleanNote,
            caller.accountId(),
            Instant.now(clock));
    DocumentFile saved = saveMetadataWithCleanup(candidate, caller, precheck.docType().getCode());
    return toResponse(
        saved, precheck.docType(), caller, precheck.emp(), LocalDate.now(clock.withZone(ZONE)));
  }

  /** Returns a presigned URL (5 min TTL) or backend proxy URL and audits sensitive access. */
  @Transactional
  public DownloadUrlResponse downloadUrl(UUID documentId) {
    CallerAccess caller = guard.requireCaller();
    DocumentFile file = guard.requireReadableFile(caller, documentId);
    DocumentType type = guard.loadType(file.getDocTypeId());
    if (type.isSensitive()) {
      guard.recordAudit(
          caller,
          file.getCompanyId(),
          AuditAction.VIEW_SENSITIVE,
          file.getId(),
          List.of(type.getCode()));
    }
    var presigned =
        storage.presignedGetUrl(
            file.getStorageBucket(),
            file.getStorageKey(),
            file.getOriginalName(),
            file.getContentType());
    String url = presigned.orElse("/api/v1/documents/" + file.getId() + "/content");
    return new DownloadUrlResponse(
        url,
        presigned.isPresent(),
        FileValidator.isPreviewable(file.getContentType()),
        file.getContentType(),
        file.getOriginalName());
  }

  /** Opens the file stream from Garage S3 after checking permissions and recording audit. */
  public FileContent content(UUID documentId) {
    CallerAccess caller = guard.requireCaller();
    DocumentFile file =
        tx.execute(status -> {
          DocumentFile found = guard.requireReadableFile(caller, documentId);
          DocumentType type = guard.loadType(found.getDocTypeId());
          if (type.isSensitive()) {
            guard.recordAudit(
                caller,
                found.getCompanyId(),
                AuditAction.VIEW_SENSITIVE,
                found.getId(),
                List.of(type.getCode()));
          }
          return found;
        });
    return new FileContent(
        file.getOriginalName(),
        file.getContentType(),
        FileValidator.isPreviewable(file.getContentType()),
        file.getSizeBytes(),
        storage.open(file.getStorageBucket(), file.getStorageKey()));
  }

  /** Deletes a document record in DB, then removes its object from Garage S3. */
  public void delete(UUID documentId) {
    CallerAccess caller = guard.requireCaller();
    DocumentFile deleted =
        tx.execute(status -> {
          DocumentFile file = guard.findFile(documentId);
          EmployeeScopeLookup.EmployeeScope emp =
              guard.requireEmployeeAccess(caller, file.getEmployeeId(), Action.DELETE);
          DocumentType type = guard.loadType(file.getDocTypeId());
          LocalDate today = LocalDate.now(clock.withZone(ZONE));
          guard.requireRetentionAccess(caller, emp, type, today);
          guard.requireSensitiveIfNeeded(caller, emp, type, today);
          files.delete(file);
          guard.recordAudit(
              caller,
              file.getCompanyId(),
              AuditAction.UPDATE,
              file.getId(),
              List.of("deleted", type.getCode()));
          return file;
        });
    storage.delete(deleted.getStorageBucket(), deleted.getStorageKey());
  }

  /**
   * Downloaded file payload: an open stream from object storage of {@code size} bytes, which the
   * web layer writes to the response and closes (TASK-063).
   */
  public record FileContent(
      String filename, String contentType, boolean previewable, long size, InputStream stream) {}

  private record UploadPrecheck(EmployeeScopeLookup.EmployeeScope emp, DocumentType docType) {}

  private DocumentFile saveMetadataWithCleanup(
      DocumentFile candidate, CallerAccess caller, String docTypeCode) {
    try {
      return tx.execute(status -> {
        DocumentFile saved = files.save(candidate);
        guard.recordAudit(
            caller, saved.getCompanyId(), AuditAction.CREATE, saved.getId(), List.of(docTypeCode));
        return saved;
      });
    } catch (RuntimeException ex) {
      storage.delete(candidate.getStorageBucket(), candidate.getStorageKey());
      throw ex;
    }
  }

  private DocumentType resolveUploadType(CallerAccess caller, UUID companyId, UUID docTypeId) {
    DocumentType docType =
        types
            .findById(docTypeId)
            .filter(t -> t.getCompanyId().equals(companyId))
            .orElseThrow(() ->
                new BusinessException(
                    DocumentErrorCode.DOC_TYPE_NOT_FOUND, "Document type not found"));
    guard.requireSensitiveIfNeeded(caller, companyId, docType);
    return docType;
  }

  private static void validateDates(
      DocumentType docType, LocalDate issuedDate, LocalDate expiresAt) {
    if (docType.isRequiresExpiry() && expiresAt == null) {
      throw new BusinessException(
          DocumentErrorCode.DOC_EXPIRY_REQUIRED, "Expiry date is required for this document type");
    }
    if (issuedDate != null && expiresAt != null && expiresAt.isBefore(issuedDate)) {
      throw new BusinessException(
          DocumentErrorCode.DOC_INVALID_DATES, "Expiry date cannot be before issued date");
    }
  }

  private EmployeeDocumentResponse toResponse(
      DocumentFile row,
      DocumentType type,
      CallerAccess caller,
      EmployeeScopeLookup.EmployeeScope emp,
      LocalDate today) {
    boolean sensitive = type != null && type.isSensitive();
    boolean retentionRestricted = guard.isRetentionRestricted(emp, type, today);
    boolean canRetention = !retentionRestricted || caller.canReidentify(emp.companyId());
    boolean canSensitive =
        !sensitive
            || caller.canViewSensitive(emp.companyId())
            || (retentionRestricted && caller.canReidentify(emp.companyId()));
    boolean canAccess = canRetention && canSensitive;
    String hiddenName =
        retentionRestricted ? "Đã ẩn (giới hạn lưu trữ sau 2 năm)" : "Đã ẩn (dữ liệu nhạy cảm)";
    int noticeDays = properties.expiryNoticeDays();
    return new EmployeeDocumentResponse(
        row.getId(),
        row.getCompanyId(),
        row.getEmployeeId(),
        row.getDocTypeId(),
        type == null ? "" : type.getCode(),
        type == null ? "" : type.getName(),
        sensitive,
        canAccess,
        canAccess && FileValidator.isPreviewable(row.getContentType()),
        canAccess ? row.getOriginalName() : hiddenName,
        canAccess ? row.getContentType() : "application/octet-stream",
        row.getSizeBytes(),
        row.getIssuedDate(),
        row.getExpiresAt(),
        DocumentExpiryHelper.status(row.getExpiresAt(), today, noticeDays),
        DocumentExpiryHelper.daysRemaining(row.getExpiresAt(), today),
        canAccess ? row.getNote() : null,
        row.getUploadedBy(),
        row.getUploadedAt());
  }

  private static UploadSource sourceOf(MultipartFile multipart) {
    if (multipart == null) {
      throw new BusinessException(DocumentErrorCode.DOC_EMPTY_FILE, "Uploaded file is required");
    }
    return UploadSource.of(multipart);
  }
}
