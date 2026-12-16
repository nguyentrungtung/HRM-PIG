package vn.hrmpig.payroll.internal.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Full formula set version response including parsed items. */
public record FormulaSetResponse(
    UUID id,
    UUID companyId,
    int versionNumber,
    boolean active,
    String note,
    String createdByName,
    Instant createdAt,
    List<FormulaItemResponse> items) {

  /** Copies items list. */
  public FormulaSetResponse {
    items = List.copyOf(items);
  }
}
