package vn.hrmpig.reporting.internal.service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import vn.hrmpig.audit.AuditAction;
import vn.hrmpig.audit.AuditEntry;
import vn.hrmpig.audit.AuditFacade;
import vn.hrmpig.audit.AuditLogFilter;
import vn.hrmpig.audit.AuditLogRecord;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeLabel;
import vn.hrmpig.organization.CompanySummary;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.reporting.internal.dto.AuditLogItemResponse;
import vn.hrmpig.reporting.internal.dto.AuditLogQuery;
import vn.hrmpig.reporting.internal.service.ReportingGuard.AuditScope;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.PageResponse;
import vn.hrmpig.shared.tenant.CurrentTenant;

/**
 * Searches and exports audit logs with Vietnam-timezone bounds, Vietnamese field labels, and
 * post-query self-auditing (US-51, UC-31).
 */
@Service
@SuppressWarnings("PMD.ExcessiveImports")
public class AuditLogQueryService {

  static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
  static final DateTimeFormatter VN_DISPLAY =
      DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss").withZone(VN_ZONE);
  static final int MAX_EXPORT_ROWS = 10_000;
  private static final int MAX_RANGE_MONTHS = 12;

  private final AuditFacade audit;
  private final OrganizationFacade organization;
  private final EmployeeFacade employees;
  private final ReportingGuard guard;
  private final CurrentTenant tenant;
  private final TransactionTemplate readTx;
  private final TransactionTemplate auditTx;

  AuditLogQueryService(
      AuditFacade audit,
      OrganizationFacade organization,
      EmployeeFacade employees,
      ReportingGuard guard,
      CurrentTenant tenant,
      PlatformTransactionManager transactionManager) {
    this.audit = audit;
    this.organization = organization;
    this.employees = employees;
    this.guard = guard;
    this.tenant = tenant;
    this.readTx = new TransactionTemplate(transactionManager);
    this.readTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    this.readTx.setReadOnly(true);
    this.auditTx = new TransactionTemplate(transactionManager);
    this.auditTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
  }

  /** Searches audit logs matching {@code query} and records a self-audit {@code VIEW} row. */
  public PageResponse<AuditLogItemResponse> search(AuditLogQuery query, int page, int size) {
    validateDateRange(query.from(), query.to());
    AuditScope scope = guard.requireAuditScope(query.companyId());
    int clampedSize = Math.clamp(size, 1, PageResponse.MAX_SIZE);
    int safePage = Math.max(page, 0);

    PageResponse<AuditLogItemResponse> response =
        tenant.callAs(
            scope.tenant(),
            () ->
                readTx.execute(status -> {
                  ResolvedTargets resolved = resolveTargets(query);
                  if (resolved.emptyIntersection()) {
                    return new PageResponse<>(List.of(), safePage, clampedSize, 0L, 0);
                  }
                  AuditLogFilter filter = toFilter(query, scope, resolved.entityIds());
                  PageResponse<AuditLogRecord> raw =
                      audit.search(filter, PageRequest.of(safePage, clampedSize));
                  return enrichPage(raw);
                }));

    recordSelfAudit(scope, AuditAction.VIEW, query);
    return response;
  }

  /** Exports up to 10,000 matching audit logs and records a self-audit {@code EXPORT} row. */
  public List<AuditLogItemResponse> export(AuditLogQuery query) {
    validateDateRange(query.from(), query.to());
    AuditScope scope = guard.requireAuditScope(query.companyId());

    List<AuditLogItemResponse> rows =
        tenant.callAs(
            scope.tenant(),
            () ->
                readTx.execute(status -> {
                  ResolvedTargets resolved = resolveTargets(query);
                  if (resolved.emptyIntersection()) {
                    return List.of();
                  }
                  AuditLogFilter filter = toFilter(query, scope, resolved.entityIds());
                  List<AuditLogRecord> raw = audit.listForExport(filter, MAX_EXPORT_ROWS + 1);
                  if (raw.size() > MAX_EXPORT_ROWS) {
                    throw new BusinessException(
                        ReportingErrorCode.EXPORT_TOO_LARGE,
                        "Too many rows to export (max " + MAX_EXPORT_ROWS + ")");
                  }
                  return enrichList(raw);
                }));

    recordSelfAudit(scope, AuditAction.EXPORT, query);
    return rows;
  }

  private void recordSelfAudit(AuditScope scope, AuditAction action, AuditLogQuery query) {
    tenant.runAs(
        scope.tenant(),
        () ->
            auditTx.executeWithoutResult(status ->
                audit.record(
                    new AuditEntry(
                        scope.selfAuditCompanyId(),
                        new AuditEntry.Actor(scope.caller().accountId(), scope.caller().email()),
                        action,
                        "AUDIT_LOG",
                        scope.caller().accountId(),
                        filterParameterNames(query)))));
  }

  private ResolvedTargets resolveTargets(AuditLogQuery query) {
    if (query.employeeId() != null) {
      Set<UUID> related = employees.employeeRelatedTargets(query.employeeId());
      if (query.entityId() != null) {
        return related.contains(query.entityId())
            ? new ResolvedTargets(Set.of(query.entityId()), false)
            : new ResolvedTargets(Set.of(), true);
      }
      return new ResolvedTargets(related, related.isEmpty());
    }
    if (query.entityId() != null) {
      return new ResolvedTargets(Set.of(query.entityId()), false);
    }
    return new ResolvedTargets(Set.of(), false);
  }

  private static AuditLogFilter toFilter(
      AuditLogQuery query, AuditScope scope, Set<UUID> entityIds) {
    Instant fromInstant =
        query.from() == null ? null : query.from().atStartOfDay(VN_ZONE).toInstant();
    Instant toInstant =
        query.to() == null
            ? null
            : query.to().plusDays(1).atStartOfDay(VN_ZONE).toInstant().minusNanos(1000);
    return new AuditLogFilter(
        scope.filterCompanyId(),
        query.actorId(),
        query.isSystemOnly(),
        query.entityType(),
        entityIds,
        query.action(),
        fromInstant,
        toInstant);
  }

  private PageResponse<AuditLogItemResponse> enrichPage(PageResponse<AuditLogRecord> page) {
    return new PageResponse<>(
        enrichList(page.content()),
        page.page(),
        page.size(),
        page.totalElements(),
        page.totalPages());
  }

  private List<AuditLogItemResponse> enrichList(List<AuditLogRecord> records) {
    if (records.isEmpty()) {
      return List.of();
    }
    Map<UUID, String> companyNames =
        organization.companies().stream()
            .collect(Collectors.toMap(CompanySummary::id, CompanySummary::name, (a, b) -> a));
    Set<UUID> employeeIds =
        records.stream()
            .filter(r -> "EMPLOYEE".equals(r.entityType()))
            .map(AuditLogRecord::entityId)
            .collect(Collectors.toSet());
    Map<UUID, EmployeeLabel> empLabels =
        employeeIds.isEmpty() ? Map.of() : employees.employeeLabels(employeeIds);

    Map<UUID, String> entityLabels = new HashMap<>();
    empLabels.forEach((id, label) -> entityLabels.put(id, label.code() + " - " + label.fullName()));

    return records.stream()
        .map(r ->
            new AuditLogItemResponse(
                r.id(),
                r.companyId(),
                r.companyId() == null
                    ? "Toàn tập đoàn"
                    : companyNames.getOrDefault(r.companyId(), r.companyId().toString()),
                r.actorId(),
                r.actorEmail(),
                r.actorId() == null
                    ? "Hệ thống (tự động)"
                    : (r.actorEmail() != null ? r.actorEmail() : r.actorId().toString()),
                r.action(),
                r.entityType(),
                r.entityId(),
                entityLabels.get(r.entityId()),
                r.fields(),
                AuditFieldLabels.labels(r.fields()),
                r.occurredAt(),
                VN_DISPLAY.format(r.occurredAt()),
                r.ipAddress() == null || r.ipAddress().isBlank() ? "—" : r.ipAddress()))
        .toList();
  }

  private static void validateDateRange(LocalDate from, LocalDate to) {
    if (from != null && to != null) {
      if (from.isAfter(to)) {
        throw new BusinessException(
            ReportingErrorCode.INVALID_DATE_RANGE, "from date must not be after to date");
      }
      if (to.isAfter(from.plusMonths(MAX_RANGE_MONTHS))) {
        throw new BusinessException(
            ReportingErrorCode.DATE_RANGE_TOO_WIDE,
            "Date range must not exceed " + MAX_RANGE_MONTHS + " months");
      }
    }
  }

  private static List<String> filterParameterNames(AuditLogQuery query) {
    List<String> used = new ArrayList<>();
    addFlag(used, "companyId", query.companyId() != null);
    addFlag(used, "systemOnly", query.isSystemOnly());
    addFlag(used, "actorId", !query.isSystemOnly() && query.actorId() != null);
    addFlag(used, "entityType", query.entityType() != null && !query.entityType().isBlank());
    addFlag(used, "entityId", query.entityId() != null);
    addFlag(used, "employeeId", query.employeeId() != null);
    addFlag(used, "action", query.action() != null);
    addFlag(used, "from", query.from() != null);
    addFlag(used, "to", query.to() != null);
    return used.isEmpty() ? List.of("all") : List.copyOf(used);
  }

  private static void addFlag(List<String> used, String name, boolean present) {
    if (present) {
      used.add(name);
    }
  }

  private record ResolvedTargets(Set<UUID> entityIds, boolean emptyIntersection) {}
}
