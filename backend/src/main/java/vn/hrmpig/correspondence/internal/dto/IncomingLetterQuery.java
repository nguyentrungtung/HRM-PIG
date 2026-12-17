package vn.hrmpig.correspondence.internal.dto;

import java.util.UUID;
import vn.hrmpig.correspondence.LetterStatus;

/** Query filters bound from request parameters for incoming letter listing. */
public record IncomingLetterQuery(
    UUID registerId,
    Integer year,
    LetterStatus status,
    Boolean overdueOnly,
    String q,
    Integer page,
    Integer size)
    implements PagedLetterQuery {}
