package vn.hrmpig.advance.internal.dto;

import java.time.LocalDate;
import java.util.UUID;
import vn.hrmpig.advance.internal.entity.AdvanceCategory;
import vn.hrmpig.advance.internal.entity.AdvanceStatus;

/** Spring MVC query parameters for listing advances. */
public record AdvanceQuery(
    AdvanceStatus status,
    AdvanceCategory category,
    UUID submitterEmployeeId,
    Boolean unsettledOnly,
    LocalDate fromDate,
    LocalDate toDate,
    String q,
    Integer page,
    Integer size) {

  /** Builds the filter value object. */
  public AdvanceFilter filter() {
    return new AdvanceFilter(
        status,
        category,
        submitterEmployeeId,
        Boolean.TRUE.equals(unsettledOnly),
        fromDate,
        toDate,
        q);
  }

  /** Zero-based page index, default 0. */
  public int pageOrDefault() {
    return page == null ? 0 : Math.max(0, page);
  }

  /** Page size, default 20. */
  public int sizeOrDefault() {
    return size == null ? 20 : size;
  }
}
