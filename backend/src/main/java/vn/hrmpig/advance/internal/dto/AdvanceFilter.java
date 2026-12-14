package vn.hrmpig.advance.internal.dto;

import java.time.LocalDate;
import java.util.UUID;
import vn.hrmpig.advance.internal.entity.AdvanceCategory;
import vn.hrmpig.advance.internal.entity.AdvanceStatus;

/** List filter for advances. */
public record AdvanceFilter(
    AdvanceStatus status,
    AdvanceCategory category,
    UUID submitterEmployeeId,
    boolean unsettledOnly,
    LocalDate fromDate,
    LocalDate toDate,
    String q) {}
