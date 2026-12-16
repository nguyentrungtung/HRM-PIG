package vn.hrmpig.correspondence.internal.dto;

import java.util.UUID;
import vn.hrmpig.correspondence.LetterStatus;

/** Query filters bound from request parameters for outgoing letter listing. */
public record OutgoingLetterQuery(
    UUID registerId,
    Integer year,
    LetterStatus status,
    Boolean mineOnly,
    String q,
    Integer page,
    Integer size)
    implements PagedLetterQuery {}
