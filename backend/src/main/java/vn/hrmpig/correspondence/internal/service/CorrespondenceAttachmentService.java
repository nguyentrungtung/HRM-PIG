package vn.hrmpig.correspondence.internal.service;

import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;
import vn.hrmpig.correspondence.LetterDirection;
import vn.hrmpig.correspondence.internal.dto.AttachmentKind;
import vn.hrmpig.correspondence.internal.dto.CorrespondenceAttachmentResponse;
import vn.hrmpig.correspondence.internal.entity.CorrespondenceAssignment;
import vn.hrmpig.correspondence.internal.entity.CorrespondenceLetter;
import vn.hrmpig.correspondence.internal.repository.CorrespondenceAssignmentRepository;
import vn.hrmpig.correspondence.internal.repository.CorrespondenceLetterRepository;
import vn.hrmpig.document.AttachmentFacade;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;

/** Handles virus-scanned attachment upload, metadata validation, and authorized download. */
@Service
public class CorrespondenceAttachmentService {

  static final String OWNER_MODULE = "correspondence";

  private final AttachmentFacade attachments;
  private final CorrespondenceLetterRepository letters;
  private final CorrespondenceAssignmentRepository assignments;
  private final OrganizationFacade orgs;
  private final CorrespondenceGuard guard;
  private final TransactionTemplate readOnlyTx;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  CorrespondenceAttachmentService(
      AttachmentFacade attachments,
      CorrespondenceLetterRepository letters,
      CorrespondenceAssignmentRepository assignments,
      OrganizationFacade orgs,
      CorrespondenceGuard guard,
      PlatformTransactionManager txManager) {
    this.attachments = attachments;
    this.letters = letters;
    this.assignments = assignments;
    this.orgs = orgs;
    this.guard = guard;
    this.readOnlyTx = new TransactionTemplate(txManager);
    this.readOnlyTx.setReadOnly(true);
  }

  /**
   * Validates file size before reading bytes, then delegates magic-byte check, ClamAV virus scan,
   * and S3 storage to {@link AttachmentFacade} outside any DB transaction.
   */
  public CorrespondenceAttachmentResponse upload(
      UUID companyId, MultipartFile file, AttachmentKind kind) {
    if (!orgs.companyVisible(companyId)) {
      throw new BusinessException(CommonErrorCode.NOT_FOUND, "Company not found");
    }
    guard.requireAny(companyId, Action.CREATE, Action.UPDATE);
    byte[] bytes = readValidatedBytes(file);
    AttachmentKind effectiveKind = kind == null ? AttachmentKind.SCAN : kind;
    Set<String> allowed = allowedContentTypes(effectiveKind);
    AttachmentFacade.StoredAttachment stored =
        attachments.store(
            companyId,
            OWNER_MODULE,
            file.getOriginalFilename(),
            bytes,
            allowed,
            CorrespondenceRules.MAX_ATTACHMENT_BYTES);
    return new CorrespondenceAttachmentResponse(
        stored.id(), stored.originalName(), stored.contentType(), stored.sizeBytes());
  }

  private static byte[] readValidatedBytes(MultipartFile file) {
    if (file == null || file.isEmpty()) {
      throw new BusinessException(
          CorrespondenceErrorCode.COR_EMPTY_FILE, "Uploaded file must not be empty");
    }
    if (file.getSize() > CorrespondenceRules.MAX_ATTACHMENT_BYTES) {
      throw new BusinessException(
          CorrespondenceErrorCode.COR_FILE_TOO_LARGE, "File exceeds maximum size of 20 MB");
    }
    try {
      return file.getBytes();
    } catch (IOException ex) {
      throw new BusinessException(
          CorrespondenceErrorCode.COR_ATTACHMENT_READ_FAILED, "Could not read uploaded file");
    }
  }

  /** Reads an attachment attached to {@code letterId}; S3 I/O runs outside DB transactions. */
  public AttachmentFacade.AttachmentContent read(UUID letterId, UUID attachmentId) {
    CallerAccess caller = guard.caller();
    readOnlyTx.executeWithoutResult(
        status -> verifyReadableAttachment(caller, letterId, attachmentId));
    return attachments
        .read(attachmentId)
        .orElseThrow(() ->
            new BusinessException(
                CorrespondenceErrorCode.COR_ATTACHMENT_NOT_FOUND, "Attachment not found"));
  }

  private void verifyReadableAttachment(CallerAccess caller, UUID letterId, UUID attachmentId) {
    CorrespondenceLetter letter =
        letters
            .findById(letterId)
            .orElseThrow(() ->
                new BusinessException(
                    CorrespondenceErrorCode.COR_LETTER_NOT_FOUND, "Letter not found"));
    if (letter.getDirection() == LetterDirection.INCOMING) {
      List<CorrespondenceAssignment> letterAssignments =
          assignments.findByLetterIdOrderByPositionAsc(letter.getId());
      guard.checkViewIncoming(caller, letter, letterAssignments);
    } else {
      guard.checkViewOutgoing(caller, letter);
    }
    boolean belongsToLetter =
        attachmentId.equals(letter.getScanAttachmentId())
            || attachmentId.equals(letter.getDraftAttachmentId());
    if (!belongsToLetter) {
      throw new BusinessException(
          CorrespondenceErrorCode.COR_ATTACHMENT_NOT_FOUND, "Attachment not linked to this letter");
    }
  }

  AttachmentFacade.StoredAttachment requireValid(
      UUID companyId, UUID attachmentId, AttachmentKind kind) {
    if (attachmentId == null) {
      return null;
    }
    AttachmentFacade.StoredAttachment meta =
        attachments
            .metadata(companyId, OWNER_MODULE, attachmentId)
            .orElseThrow(() ->
                new BusinessException(
                    CorrespondenceErrorCode.COR_ATTACHMENT_NOT_FOUND, "Attachment not found"));
    if (!allowedContentTypes(kind).contains(meta.contentType())) {
      throw new BusinessException(
          CorrespondenceErrorCode.COR_ATTACHMENT_READ_FAILED,
          "Attachment type is not valid for " + kind);
    }
    return meta;
  }

  private static Set<String> allowedContentTypes(AttachmentKind kind) {
    return kind == AttachmentKind.SCAN
        ? CorrespondenceRules.SCAN_CONTENT_TYPES
        : CorrespondenceRules.DRAFT_CONTENT_TYPES;
  }
}
