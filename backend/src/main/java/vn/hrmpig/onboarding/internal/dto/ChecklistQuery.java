package vn.hrmpig.onboarding.internal.dto;

import java.util.UUID;
import vn.hrmpig.onboarding.ChecklistKind;
import vn.hrmpig.onboarding.ChecklistStatus;

/** Query parameters for listing company checklists. */
public record ChecklistQuery(
    ChecklistKind kind,
    ChecklistStatus status,
    UUID employeeId,
    Boolean mine,
    String q,
    Integer page,
    Integer size) {

  /** Converts to filter criteria. */
  public ChecklistFilter filter() {
    return new ChecklistFilter(kind, status, employeeId, Boolean.TRUE.equals(mine), q);
  }

  /** Zero-based page index defaulting to 0. */
  public int pageOrDefault() {
    return page == null ? 0 : page;
  }

  /** Page size defaulting to 20. */
  public int sizeOrDefault() {
    return size == null ? 20 : size;
  }
}
