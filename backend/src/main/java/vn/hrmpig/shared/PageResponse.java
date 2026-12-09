package vn.hrmpig.shared;

import java.util.List;
import org.springframework.data.domain.Page;

/**
 * Page of results returned by list endpoints.
 *
 * @param content items of this page
 * @param page zero-based page index
 * @param size requested page size (at most {@link #MAX_SIZE})
 * @param totalElements total number of items
 * @param totalPages total number of pages
 */
public record PageResponse<T>(
    List<T> content, int page, int size, long totalElements, int totalPages) {

  /** Largest page size a client may request (backend.md §4). */
  public static final int MAX_SIZE = 100;

  /** Copies a Spring Data page. */
  public static <T> PageResponse<T> from(Page<T> page) {
    return new PageResponse<>(
        page.getContent(),
        page.getNumber(),
        page.getSize(),
        page.getTotalElements(),
        page.getTotalPages());
  }
}
