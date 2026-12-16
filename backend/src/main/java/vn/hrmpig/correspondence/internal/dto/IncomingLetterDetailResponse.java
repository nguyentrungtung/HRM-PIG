package vn.hrmpig.correspondence.internal.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import vn.hrmpig.correspondence.LetterStatus;

/** Full incoming letter details with handling assignment history. */
public record IncomingLetterDetailResponse(
    UUID id,
    UUID companyId,
    UUID registerId,
    String registerName,
    int year,
    int number,
    String formattedNumber,
    String originalNumber,
    LocalDate documentDate,
    LocalDate receivedDate,
    String sender,
    String subject,
    String content,
    UUID scanAttachmentId,
    String scanAttachmentName,
    LetterStatus status,
    boolean hasOverdueAssignment,
    List<LetterAssignmentResponse> assignments,
    Instant createdAt,
    Instant updatedAt,
    long version) {}
