package vn.hrmpig.correspondence.internal.dto;

import java.util.UUID;
import vn.hrmpig.correspondence.LetterStatus;
import vn.hrmpig.shared.PageResponse;

/** Query filters bound from request parameters for incoming letter listing. */
public record IncomingLetterQuery(
    UUID registerId,
    Integer year,
    LetterStatus status,
    Boolean overdueOnly,
    String q,
    Integer page,
    Integer size) {

  /** Returns zero-based page index, defaulting to 0. */
  public int pageOrDefault() {
    return page == null ? 0 : page;
  }

  /** Returns bounded page size in {@code [1, PageResponse.MAX_SIZE]}, defaulting to 20. */
  public int sizeOrDefault() {
    return size == null ? 20 : Math.min(Math.max(1, size), PageResponse.MAX_SIZE);
  }
}
