package vn.hrmpig.reporting.internal.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import vn.hrmpig.document.DocumentFacade;
import vn.hrmpig.document.ExpiringDocumentItem;
import vn.hrmpig.document.ExpiringDocumentsSummary;
import vn.hrmpig.employee.EmployeeDashboardStats;
import vn.hrmpig.employee.EmployeeDashboardStats.BirthdayEntry;
import vn.hrmpig.employee.EmployeeDashboardStats.DashboardQuery;
import vn.hrmpig.employee.EmployeeDashboardStats.MonthlyTrendPoint;
import vn.hrmpig.employee.EmployeeDashboardStats.UnitCount;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.ExpiringContractItem;
import vn.hrmpig.identity.DataScope.CompanyReach;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.organization.UnitSummary;
import vn.hrmpig.reporting.internal.dto.ContractBreakdownResponse;
import vn.hrmpig.reporting.internal.dto.HeadcountReportResponse.Scope;
import vn.hrmpig.reporting.internal.dto.HrDashboardResponse;
import vn.hrmpig.reporting.internal.dto.HrDashboardResponse.BirthdaysWidget;
import vn.hrmpig.reporting.internal.dto.HrDashboardResponse.DashboardBirthdayItem;
import vn.hrmpig.reporting.internal.dto.HrDashboardResponse.DashboardExpiringContractItem;
import vn.hrmpig.reporting.internal.dto.HrDashboardResponse.DashboardExpiringDocumentItem;
import vn.hrmpig.reporting.internal.dto.HrDashboardResponse.DashboardKpis;
import vn.hrmpig.reporting.internal.dto.HrDashboardResponse.DashboardPendingRequestItem;
import vn.hrmpig.reporting.internal.dto.HrDashboardResponse.ExpiringContractsWidget;
import vn.hrmpig.reporting.internal.dto.HrDashboardResponse.ExpiringDocumentsWidget;
import vn.hrmpig.reporting.internal.dto.HrDashboardResponse.GenderBreakdown;
import vn.hrmpig.reporting.internal.dto.HrDashboardResponse.MonthlyHeadcountTrendPoint;
import vn.hrmpig.reporting.internal.dto.HrDashboardResponse.PendingRequestsWidget;
import vn.hrmpig.reporting.internal.dto.HrDashboardResponse.UnitStructureItem;
import vn.hrmpig.reporting.internal.service.ReportingGuard.DashboardScope;
import vn.hrmpig.reporting.internal.service.ReportingPeriodSupport.PeriodBounds;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;
import vn.hrmpig.shared.tenant.CurrentTenant;
import vn.hrmpig.workflow.WorkflowFacade;
import vn.hrmpig.workflow.WorkflowFacade.PendingRequestsQuery;
import vn.hrmpig.workflow.WorkflowFacade.PendingRequestsSummary;

/** Aggregates scoped HR dashboard metrics and operational widgets in a read-only transaction. */
@Service
@SuppressWarnings("PMD.ExcessiveImports")
public class HrDashboardService {

  static final int EXPIRY_NOTICE_DAYS = 30;
  static final int WIDGET_LIMIT = 10;

  private final OrganizationFacade organization;
  private final EmployeeFacade employees;
  private final DocumentFacade documents;
  private final WorkflowFacade workflows;
  private final ReportingGuard guard;
  private final CurrentTenant tenant;
  private final TransactionTemplate readTx;
  private final Clock clock;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  HrDashboardService(
      OrganizationFacade organization,
      EmployeeFacade employees,
      DocumentFacade documents,
      WorkflowFacade workflows,
      ReportingGuard guard,
      CurrentTenant tenant,
      PlatformTransactionManager transactionManager,
      Clock clock) {
    this.organization = organization;
    this.employees = employees;
    this.documents = documents;
    this.workflows = workflows;
    this.guard = guard;
    this.tenant = tenant;
    this.clock = clock;
    this.readTx = new TransactionTemplate(transactionManager);
    this.readTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    this.readTx.setReadOnly(true);
  }

  /** Computes the HR dashboard metrics and operational blocks within the caller's scope. */
  public HrDashboardResponse dashboard(String monthParam, UUID companyId, UUID unitId) {
    PeriodBounds bounds = ReportingPeriodSupport.resolvePeriod(clock, monthParam);
    DashboardScope scope = guard.requireDashboardScope(companyId, unitId);
    return tenant.callAs(
        scope.tenant(), () -> readTx.execute(status -> buildDashboard(bounds, scope)));
  }

  private HrDashboardResponse buildDashboard(PeriodBounds bounds, DashboardScope scope) {
    Set<UUID> unitFilter = resolveUnitFilter(scope);
    Set<UUID> targetCompanies = scope.companyIds();
    LocalDate today = bounds.today();
    LocalDate expiryEnd = today.plusDays(EXPIRY_NOTICE_DAYS);

    EmployeeDashboardStats empStats =
        employees.hrDashboardStats(
            new DashboardQuery(
                targetCompanies,
                unitFilter,
                bounds.start(),
                bounds.end(),
                bounds.asOf(),
                today,
                EXPIRY_NOTICE_DAYS,
                WIDGET_LIMIT));
    ExpiringDocumentsSummary docSummary =
        documents.expiringSummary(
            new ExpiringDocumentsSummary.Query(
                targetCompanies, unitFilter, today, expiryEnd, WIDGET_LIMIT));
    PendingRequestsSummary wfSummary =
        workflows.pendingSummary(
            new PendingRequestsQuery(targetCompanies, unitFilter, WIDGET_LIMIT));

    Map<UUID, UnitSummary> unitMap = loadUnitMap(targetCompanies, empStats);
    return assembleResponse(bounds, scope, empStats, docSummary, wfSummary, unitMap);
  }

  private Set<UUID> resolveUnitFilter(DashboardScope scope) {
    UUID unitId = scope.unitId();
    if (unitId == null) {
      return Set.of();
    }
    UUID unitCompany =
        organization
            .unitCompanyId(unitId)
            .orElseThrow(() -> new BusinessException(CommonErrorCode.NOT_FOUND, "Unit not found"));
    if (!unitCompany.equals(scope.effectiveCompanyId())) {
      throw new BusinessException(CommonErrorCode.NOT_FOUND, "Unit not found");
    }
    checkUnitDataScope(scope, unitId);
    return organization.unitSubtree(unitId);
  }

  private static void checkUnitDataScope(DashboardScope scope, UUID unitId) {
    if (scope.groupAuthorized() || scope.wholeCompany()) {
      return;
    }
    CompanyReach reach = scope.caller().scope().companies().get(scope.effectiveCompanyId());
    if (reach == null || !reach.unitIds().contains(unitId)) {
      throw new BusinessException(CommonErrorCode.FORBIDDEN, "Outside your unit rights");
    }
  }

  private Map<UUID, UnitSummary> loadUnitMap(
      Set<UUID> companyIds, EmployeeDashboardStats empStats) {
    if (empStats.unitCounts().isEmpty() && empStats.birthdays().isEmpty()) {
      return Map.of();
    }
    Map<UUID, UnitSummary> map = new LinkedHashMap<>();
    for (UUID cid : companyIds) {
      for (UnitSummary unit : organization.units(cid)) {
        map.putIfAbsent(unit.id(), unit);
      }
    }
    return map;
  }

  private static HrDashboardResponse assembleResponse(
      PeriodBounds bounds,
      DashboardScope scope,
      EmployeeDashboardStats empStats,
      ExpiringDocumentsSummary docSummary,
      PendingRequestsSummary wfSummary,
      Map<UUID, UnitSummary> unitMap) {
    Scope effectiveScope = resolveEffectiveScope(scope);
    DashboardKpis kpis =
        new DashboardKpis(
            empStats.opening(),
            empStats.joined(),
            empStats.left(),
            empStats.closing(),
            ReportingPeriodSupport.turnoverRatePct(
                empStats.opening(), empStats.left(), empStats.closing()));

    List<UnitStructureItem> unitItems = mapUnitBreakdown(empStats.unitCounts(), unitMap);
    GenderBreakdown genderBreakdown =
        new GenderBreakdown(
            empStats.maleCount(), empStats.femaleCount(), empStats.otherGenderCount());
    ContractBreakdownResponse contractBreakdown =
        new ContractBreakdownResponse(
            empStats.probationContracts(),
            empStats.fixedTermContracts(),
            empStats.indefiniteContracts(),
            empStats.noContractCount());
    ExpiringContractsWidget expiringContracts = mapExpiringContracts(empStats, bounds.today());
    ExpiringDocumentsWidget expiringDocuments = mapExpiringDocuments(docSummary, bounds.today());
    BirthdaysWidget birthdays = mapBirthdays(empStats, unitMap);
    PendingRequestsWidget pendingRequests = mapPendingRequests(wfSummary);
    List<MonthlyHeadcountTrendPoint> monthlyTrend = mapMonthlyTrend(empStats.monthlyTrend());

    return new HrDashboardResponse(
        bounds.month().toString(),
        bounds.start(),
        bounds.end(),
        bounds.asOf(),
        bounds.today(),
        effectiveScope,
        scope.effectiveCompanyId(),
        scope.unitId(),
        kpis,
        unitItems,
        genderBreakdown,
        contractBreakdown,
        expiringContracts,
        expiringDocuments,
        birthdays,
        pendingRequests,
        monthlyTrend);
  }

  private static List<MonthlyHeadcountTrendPoint> mapMonthlyTrend(List<MonthlyTrendPoint> points) {
    if (points == null) {
      return List.of();
    }
    return points.stream()
        .map(p ->
            new MonthlyHeadcountTrendPoint(
                p.month(),
                p.opening(),
                p.joined(),
                p.left(),
                p.closing(),
                ReportingPeriodSupport.turnoverRatePct(p.opening(), p.left(), p.closing())))
        .toList();
  }

  private static Scope resolveEffectiveScope(DashboardScope scope) {
    if (scope.unitId() != null) {
      return Scope.UNIT;
    }
    if (scope.groupAuthorized() && scope.effectiveCompanyId() == null) {
      return Scope.GROUP;
    }
    return scope.wholeCompany() ? Scope.COMPANY : Scope.UNIT;
  }

  private static List<UnitStructureItem> mapUnitBreakdown(
      List<UnitCount> counts, Map<UUID, UnitSummary> unitMap) {
    return counts.stream()
        .map(uc -> {
          UnitSummary unit = unitMap.get(uc.unitId());
          String code = unit != null ? unit.code() : "";
          String name = unit != null ? unit.name() : "";
          return new UnitStructureItem(uc.unitId(), code, name, uc.count());
        })
        .toList();
  }

  private static ExpiringContractsWidget mapExpiringContracts(
      EmployeeDashboardStats empStats, LocalDate today) {
    List<DashboardExpiringContractItem> items =
        empStats.expiringContracts().stream().map(c -> toContractItem(c, today)).toList();
    return new ExpiringContractsWidget(empStats.expiringContractsTotal(), items);
  }

  private static DashboardExpiringContractItem toContractItem(
      ExpiringContractItem c, LocalDate today) {
    long days = ChronoUnit.DAYS.between(today, c.endDate());
    return new DashboardExpiringContractItem(
        c.contractId(),
        c.employeeId(),
        c.employeeCode(),
        c.employeeName(),
        c.number(),
        c.endDate(),
        days);
  }

  private static ExpiringDocumentsWidget mapExpiringDocuments(
      ExpiringDocumentsSummary summary, LocalDate today) {
    List<DashboardExpiringDocumentItem> items =
        summary.items().stream().map(item -> toDocumentItem(item, today)).toList();
    return new ExpiringDocumentsWidget(summary.accessible(), summary.totalCount(), items);
  }

  private static DashboardExpiringDocumentItem toDocumentItem(
      ExpiringDocumentsSummary.Item entry, LocalDate today) {
    ExpiringDocumentItem doc = entry.document();
    long days = ChronoUnit.DAYS.between(today, doc.expiresAt());
    return new DashboardExpiringDocumentItem(
        doc.documentId(),
        doc.employeeId(),
        doc.employeeName(),
        doc.docTypeName(),
        doc.documentName(),
        doc.sensitive(),
        entry.canAccess(),
        doc.expiresAt(),
        days);
  }

  private static BirthdaysWidget mapBirthdays(
      EmployeeDashboardStats empStats, Map<UUID, UnitSummary> unitMap) {
    List<DashboardBirthdayItem> items =
        empStats.birthdays().stream().map(b -> toBirthdayItem(b, unitMap)).toList();
    return new BirthdaysWidget(empStats.birthdaysTotal(), items);
  }

  private static DashboardBirthdayItem toBirthdayItem(
      BirthdayEntry b, Map<UUID, UnitSummary> unitMap) {
    UnitSummary unit = b.unitId() != null ? unitMap.get(b.unitId()) : null;
    return new DashboardBirthdayItem(
        b.employeeId(),
        b.employeeCode(),
        b.fullName(),
        b.unitId(),
        unit != null ? unit.name() : null,
        b.month(),
        b.day());
  }

  private static PendingRequestsWidget mapPendingRequests(PendingRequestsSummary summary) {
    List<DashboardPendingRequestItem> items =
        summary.items().stream()
            .map(r ->
                new DashboardPendingRequestItem(
                    r.requestId(),
                    r.employeeId(),
                    r.submitterName(),
                    r.typeName(),
                    r.status(),
                    r.fromDate(),
                    r.toDate(),
                    r.submittedAt()))
            .toList();
    return new PendingRequestsWidget(summary.accessible(), summary.totalCount(), items);
  }
}
