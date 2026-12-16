package vn.hrmpig.reporting.internal.dto;

import java.time.LocalDate;
import java.util.List;

/** Consolidated monthly headcount report (US-23). */
public record HeadcountReportResponse(
    String month,
    LocalDate periodStart,
    LocalDate periodEnd,
    LocalDate asOf,
    Scope scope,
    List<CompanyHeadcountItemResponse> companies,
    CompanyHeadcountItemResponse groupTotal) {

  /** Copies the company list defensively. */
  public HeadcountReportResponse {
    companies = companies == null ? List.of() : List.copyOf(companies);
  }

  /** Effective scope of the report returned to the caller. */
  public enum Scope {
    GROUP,
    COMPANY,
    UNIT
  }
}
