package vn.hrmpig.reporting.internal.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import vn.hrmpig.reporting.internal.dto.HeadcountReportResponse.Scope;

/**
 * Aggregated HR dashboard payload scoped to the caller's permissions and filters (US-48, UC-29).
 */
public record HrDashboardResponse(
    String month,
    LocalDate periodStart,
    LocalDate periodEnd,
    LocalDate asOf,
    LocalDate today,
    Scope scope,
    UUID companyId,
    UUID unitId,
    DashboardKpis kpis,
    List<UnitStructureItem> unitBreakdown,
    GenderBreakdown genderBreakdown,
    ContractBreakdownResponse contractBreakdown,
    ExpiringContractsWidget expiringContracts,
    ExpiringDocumentsWidget expiringDocuments,
    BirthdaysWidget birthdays,
    PendingRequestsWidget pendingRequests,
    List<MonthlyHeadcountTrendPoint> monthlyTrend) {

  /** Top KPI summary cards for the selected month. */
  public record DashboardKpis(
      long opening, long joined, long left, long closing, double turnoverRatePct) {}

  /** One month in the rolling 6-month headcount trend ending at the selected month. */
  public record MonthlyHeadcountTrendPoint(
      String month, long opening, long joined, long left, long closing, double turnoverRatePct) {}

  /** Active headcount in one organizational unit. */
  public record UnitStructureItem(UUID unitId, String unitCode, String unitName, long count) {}

  /** Gender distribution among active employees at period end. */
  public record GenderBreakdown(long male, long female, long other) {}

  /** Operational widget for contracts expiring within 30 days of today. */
  public record ExpiringContractsWidget(
      long totalCount, List<DashboardExpiringContractItem> items) {}

  /** One expiring contract row in the dashboard widget. */
  public record DashboardExpiringContractItem(
      UUID contractId,
      UUID employeeId,
      String employeeCode,
      String employeeName,
      String contractNumber,
      LocalDate endDate,
      long daysRemaining) {}

  /** Operational widget for employee documents expiring within 30 days of today. */
  public record ExpiringDocumentsWidget(
      boolean accessible, long totalCount, List<DashboardExpiringDocumentItem> items) {}

  /** One expiring document row (name masked when {@code canAccess} is false per BR-23). */
  public record DashboardExpiringDocumentItem(
      UUID documentId,
      UUID employeeId,
      String employeeName,
      String docTypeName,
      String originalName,
      boolean sensitive,
      boolean canAccess,
      LocalDate expiresAt,
      long daysRemaining) {}

  /** Widget listing employees whose birthday falls in the selected month. */
  public record BirthdaysWidget(long totalCount, List<DashboardBirthdayItem> items) {}

  /** One birthday entry without birth year. */
  public record DashboardBirthdayItem(
      UUID employeeId,
      String employeeCode,
      String fullName,
      UUID unitId,
      String unitName,
      int birthMonth,
      int birthDay) {}

  /** Operational widget for open workflow requests awaiting decision. */
  public record PendingRequestsWidget(
      boolean accessible, long totalCount, List<DashboardPendingRequestItem> items) {}

  /** One open request row, oldest submitted first. */
  public record DashboardPendingRequestItem(
      UUID requestId,
      UUID employeeId,
      String submitterName,
      String typeName,
      String status,
      LocalDate fromDate,
      LocalDate toDate,
      Instant submittedAt) {}
}
