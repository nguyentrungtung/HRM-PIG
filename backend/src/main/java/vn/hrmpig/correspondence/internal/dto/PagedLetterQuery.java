package vn.hrmpig.correspondence.internal.dto;

import vn.hrmpig.shared.PageResponse;

/** Common pagination parameters and defaults for correspondence query DTOs. */
public interface PagedLetterQuery {

  /** Zero-based page index requested by the caller, or {@code null} for default. */
  Integer page();

  /** Page size requested by the caller, or {@code null} for default. */
  Integer size();

  /** Returns zero-based page index, defaulting to 0. */
  default int pageOrDefault() {
    return page() == null ? 0 : page();
  }

  /** Returns bounded page size in {@code [1, PageResponse.MAX_SIZE]}, defaulting to 20. */
  default int sizeOrDefault() {
    return size() == null ? 20 : Math.min(Math.max(1, size()), PageResponse.MAX_SIZE);
  }
}
