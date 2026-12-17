package vn.hrmpig.correspondence.internal.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import vn.hrmpig.correspondence.LetterStatus;

/** Full outgoing letter details with workflow approval timeline and attachments. */
public record OutgoingLetterDetailResponse(
    UUID id,
    UUID companyId,
    UUID registerId,
    String registerName,
    int year,
    Integer number,
    String formattedNumber,
    String subject,
    String content,
    String recipient,
    UUID authorEmployeeId,
    UUID authorAccountId,
    String authorName,
    UUID workflowRequestId,
    String lastRejectionReason,
    Instant numberedAt,
    Instant publishedAt,
    UUID publishedByAccountId,
    String publishedByName,
    UUID draftAttachmentId,
    String draftAttachmentName,
    UUID scanAttachmentId,
    String scanAttachmentName,
    LetterStatus status,
    List<ApprovalStepResponse> approvalSteps,
    Instant createdAt,
    Instant updatedAt,
    long version) {}
