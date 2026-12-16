package vn.hrmpig.correspondence.internal.dto;

import java.time.Instant;
import java.util.UUID;
import vn.hrmpig.correspondence.LetterStatus;

/** Outgoing letter summary row for paginated lists. */
public record OutgoingLetterSummaryResponse(
    UUID id,
    UUID registerId,
    String registerName,
    int year,
    Integer number,
    String formattedNumber,
    String subject,
    String recipient,
    UUID authorEmployeeId,
    UUID authorAccountId,
    String authorName,
    LetterStatus status,
    Instant numberedAt,
    Instant publishedAt,
    Instant createdAt,
    long version) {}
