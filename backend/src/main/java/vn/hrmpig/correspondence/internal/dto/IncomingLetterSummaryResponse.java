package vn.hrmpig.correspondence.internal.dto;

import java.time.LocalDate;
import java.util.UUID;
import vn.hrmpig.correspondence.LetterStatus;

/** Incoming letter summary row for paginated lists. */
public record IncomingLetterSummaryResponse(
    UUID id,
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
    LetterStatus status,
    boolean hasOverdueAssignment,
    LocalDate nextDueDate,
    String currentAssignees,
    long version) {}
