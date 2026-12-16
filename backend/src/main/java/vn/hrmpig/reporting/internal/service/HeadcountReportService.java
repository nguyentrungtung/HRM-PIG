package vn.hrmpig.reporting.internal.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import vn.hrmpig.audit.AuditAction;
import vn.hrmpig.audit.AuditEntry;
import vn.hrmpig.audit.AuditFacade;
import vn.hrmpig.employee.CompanyHeadcountStats;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.UnitHeadcountStats;
import vn.hrmpig.organization.CompanySummary;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.organization.UnitSummary;
import vn.hrmpig.reporting.internal.dto.CompanyHeadcountItemResponse;
import vn.hrmpig.reporting.internal.dto.ContractBreakdownResponse;
import vn.hrmpig.reporting.internal.dto.HeadcountReportResponse;
import vn.hrmpig.reporting.internal.dto.HeadcountReportResponse.Scope;
import vn.hrmpig.reporting.internal.dto.UnitHeadcountItemResponse;
import vn.hrmpig.reporting.internal.service.ReportingGuard.HeadcountScope;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.tenant.CurrentTenant;

/** Computes consolidated monthly headcount reports and exports (US-23, UC-15). */
@Service
@SuppressWarnings("PMD.ExcessiveImports")
public class HeadcountReportService {

  private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
  private static final Pattern MONTH_PATTERN = Pattern.compile("^[0-9]{4}-(0[1-9]|1[0-2])$");
  private static final int RATE_SCALE = 2;

  private final OrganizationFacade organization;
  private final EmployeeFacade employees;
  private final AuditFacade audit;
  private final ReportingGuard guard;
  private final CurrentTenant tenant;
  private final TransactionTemplate readTx;
  private final TransactionTemplate auditTx;
  private final Clock clock;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  HeadcountReportService(
      OrganizationFacade organization,
      EmployeeFacade employees,
      AuditFacade audit,
      ReportingGuard guard,
      CurrentTenant tenant,
      PlatformTransactionManager transactionManager,
      Clock clock) {
    this.organization = organization;
    this.employees = employees;
    this.audit = audit;
    this.guard = guard;
    this.tenant = tenant;
    this.clock = clock;
    this.readTx = new TransactionTemplate(transactionManager);
    this.readTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    this.readTx.setReadOnly(true);
    this.auditTx = new TransactionTemplate(transactionManager);
    this.auditTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
  }

  /** Monthly summary report across visible companies (with group total when authorized). */
  public HeadcountReportResponse report(String monthParam, UUID companyId) {
    PeriodBounds bounds = resolvePeriod(monthParam);
    HeadcountScope scope = guard.requireHeadcountScope(companyId);
    return tenant.callAs(
        scope.tenant(), () -> readTx.execute(status -> buildReport(bounds, scope)));
  }

  /** Unit drill-down of one visible company for the given month. */
  public List<UnitHeadcountItemResponse> companyUnits(UUID companyId, String monthParam) {
    PeriodBounds bounds = resolvePeriod(monthParam);
    HeadcountScope scope = guard.requireHeadcountScope(companyId);
    return tenant.callAs(
        scope.tenant(), () -> readTx.execute(status -> loadUnits(companyId, bounds)));
  }

  /** Builds both company summary and per-unit details and records an {@code EXPORT} audit entry. */
  public ExportBundle export(String monthParam, UUID companyId) {
    PeriodBounds bounds = resolvePeriod(monthParam);
    HeadcountScope scope = guard.requireHeadcountScope(companyId);
    ExportBundle bundle =
        tenant.callAs(
            scope.tenant(),
            () ->
                readTx.execute(status -> {
                  HeadcountReportResponse report = buildReport(bounds, scope);
                  Map<UUID, List<UnitHeadcountItemResponse>> units = new LinkedHashMap<>();
                  for (CompanyHeadcountItemResponse c : report.companies()) {
                    units.put(c.companyId(), loadUnits(c.companyId(), bounds));
                  }
                  return new ExportBundle(report, units);
                }));

    recordExportAudit(scope, bounds.month());
    return bundle;
  }

  private HeadcountReportResponse buildReport(PeriodBounds bounds, HeadcountScope scope) {
    List<CompanySummary> visibleCompanies =
        organization.companies().stream()
            .filter(c -> scope.filterCompanyId() == null || scope.filterCompanyId().equals(c.id()))
            .toList();
    List<UUID> companyIds = visibleCompanies.stream().map(CompanySummary::id).toList();
    Map<UUID, CompanyHeadcountStats> statsByCompany =
        employees.headcountStats(companyIds, bounds.start(), bounds.end(), bounds.asOf()).stream()
            .collect(Collectors.toMap(CompanyHeadcountStats::companyId, s -> s));

    List<CompanyHeadcountItemResponse> items = new ArrayList<>();
    for (CompanySummary company : visibleCompanies) {
      CompanyHeadcountStats s = statsByCompany.get(company.id());
      if (s == null) {
        continue;
      }
      boolean active = "ACTIVE".equals(company.status());
      if (!active && !hasPeriodActivity(s)) {
        continue;
      }
      items.add(toCompanyItem(company, s));
    }

    boolean includeGroupTotal = scope.groupAuthorized() && scope.filterCompanyId() == null;
    CompanyHeadcountItemResponse groupTotal = includeGroupTotal ? sumGroupTotal(items) : null;
    Scope effectiveScope =
        includeGroupTotal ? Scope.GROUP : (scope.wholeCompany() ? Scope.COMPANY : Scope.UNIT);
    return new HeadcountReportResponse(
        bounds.month().toString(),
        bounds.start(),
        bounds.end(),
        bounds.asOf(),
        effectiveScope,
        items,
        groupTotal);
  }

  private List<UnitHeadcountItemResponse> loadUnits(UUID companyId, PeriodBounds bounds) {
    Map<UUID, UnitSummary> unitMap =
        organization.units(companyId).stream()
            .collect(Collectors.toMap(UnitSummary::id, u -> u, (a, b) -> a, LinkedHashMap::new));
    List<UnitHeadcountStats> stats =
        employees.unitHeadcountStats(companyId, bounds.start(), bounds.end(), bounds.asOf());
    List<UnitHeadcountItemResponse> result = new ArrayList<>(stats.size());
    for (UnitHeadcountStats s : stats) {
      UnitSummary u = unitMap.get(s.unitId());
      if (u == null) {
        continue;
      }
      result.add(
          new UnitHeadcountItemResponse(
              u.id(),
              u.code(),
              u.name(),
              u.parentId(),
              s.opening(),
              s.joined(),
              s.left(),
              s.closing(),
              turnoverRatePct(s.opening(), s.left(), s.closing()),
              s.expiringContracts(),
              new ContractBreakdownResponse(
                  s.probationContracts(),
                  s.fixedTermContracts(),
                  s.indefiniteContracts(),
                  s.noContractCount())));
    }
    return List.copyOf(result);
  }

  private void recordExportAudit(HeadcountScope scope, YearMonth month) {
    List<String> fields =
        scope.filterCompanyId() == null ? List.of("month") : List.of("month", "companyId");
    UUID entityId =
        scope.selfAuditCompanyId() != null
            ? scope.selfAuditCompanyId()
            : scope.caller().accountId();
    tenant.runAs(
        scope.tenant(),
        () ->
            auditTx.executeWithoutResult(status ->
                audit.record(
                    new AuditEntry(
                        scope.selfAuditCompanyId(),
                        new AuditEntry.Actor(scope.caller().accountId(), scope.caller().email()),
                        AuditAction.EXPORT,
                        "HEADCOUNT_REPORT",
                        entityId,
                        fields))));
    if (month == null) {
      throw new IllegalStateException("month must not be null");
    }
  }

  private PeriodBounds resolvePeriod(String monthParam) {
    LocalDate today = LocalDate.now(clock.withZone(VN_ZONE));
    YearMonth currentMonth = YearMonth.from(today);
    YearMonth ym;
    if (monthParam == null || monthParam.isBlank()) {
      ym = currentMonth;
    } else {
      String trimmed = monthParam.trim();
      if (!MONTH_PATTERN.matcher(trimmed).matches()) {
        throw new BusinessException(ReportingErrorCode.INVALID_MONTH, "month must match YYYY-MM");
      }
      ym = YearMonth.parse(trimmed);
    }
    LocalDate start = ym.atDay(1);
    LocalDate end = ym.atEndOfMonth();
    LocalDate asOf = ym.isAfter(currentMonth) ? end : (today.isBefore(end) ? today : end);
    return new PeriodBounds(ym, start, end, asOf);
  }

  private static boolean hasPeriodActivity(CompanyHeadcountStats s) {
    return s.opening() > 0
        || s.joined() > 0
        || s.left() > 0
        || s.closing() > 0
        || s.expiringContracts() > 0;
  }

  private static CompanyHeadcountItemResponse toCompanyItem(
      CompanySummary c, CompanyHeadcountStats s) {
    return new CompanyHeadcountItemResponse(
        c.id(),
        c.code(),
        c.name(),
        c.status(),
        s.opening(),
        s.joined(),
        s.left(),
        s.closing(),
        turnoverRatePct(s.opening(), s.left(), s.closing()),
        s.expiringContracts(),
        new ContractBreakdownResponse(
            s.probationContracts(),
            s.fixedTermContracts(),
            s.indefiniteContracts(),
            s.noContractCount()));
  }

  private static CompanyHeadcountItemResponse sumGroupTotal(
      List<CompanyHeadcountItemResponse> items) {
    long opening = 0;
    long joined = 0;
    long left = 0;
    long closing = 0;
    long expiring = 0;
    long probation = 0;
    long fixedTerm = 0;
    long indefinite = 0;
    long noContract = 0;
    for (CompanyHeadcountItemResponse c : items) {
      opening += c.opening();
      joined += c.joined();
      left += c.left();
      closing += c.closing();
      expiring += c.expiringContracts();
      probation += c.contracts().probation();
      fixedTerm += c.contracts().fixedTerm();
      indefinite += c.contracts().indefinite();
      noContract += c.contracts().noContract();
    }
    return new CompanyHeadcountItemResponse(
        null,
        null,
        "Tổng tập đoàn",
        null,
        opening,
        joined,
        left,
        closing,
        turnoverRatePct(opening, left, closing),
        expiring,
        new ContractBreakdownResponse(probation, fixedTerm, indefinite, noContract));
  }

  private static double turnoverRatePct(long opening, long left, long closing) {
    long sum = opening + closing;
    if (sum <= 0 || left <= 0) {
      return 0.0;
    }
    return BigDecimal.valueOf(left * 200L)
        .divide(BigDecimal.valueOf(sum), RATE_SCALE, RoundingMode.HALF_UP)
        .doubleValue();
  }

  private record PeriodBounds(YearMonth month, LocalDate start, LocalDate end, LocalDate asOf) {}

  /** Report summary paired with per-company unit breakdowns for 2-sheet Excel export. */
  public record ExportBundle(
      HeadcountReportResponse report, Map<UUID, List<UnitHeadcountItemResponse>> unitsByCompany) {}
}
