package vn.hrmpig.workflow.internal.service;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.Feature;
import vn.hrmpig.workflow.WorkdayCalendarPort.Half;
import vn.hrmpig.workflow.WorkflowFacade.ApprovedRequest;
import vn.hrmpig.workflow.WorkflowFacade.PendingRequest;
import vn.hrmpig.workflow.WorkflowFacade.PendingRequestSummaryItem;
import vn.hrmpig.workflow.WorkflowFacade.PendingRequestsQuery;
import vn.hrmpig.workflow.WorkflowFacade.PendingRequestsSummary;

/**
 * Reads approved requests that matter to the timesheet with their system values (TASK-036 §3 C):
 * values are stored by field id, so they are joined to the type's fields to find their system key.
 */
@Component
class ApprovedRequestReader {

  private static final String SQL =
      "select r.id, r.submitter_employee_id, r.template_code, r.from_date,"
          + " coalesce(r.to_date, r.from_date),"
          + " max(case when f.system_key = 'kind' then v.value end),"
          + " max(case when f.system_key = 'from_session' then v.value end),"
          + " max(case when f.system_key = 'to_session' then v.value end),"
          + " max(case when f.system_key = 'hours' then v.value end)"
          + " from wf_request r"
          + " left join wf_request_value v on v.request_id = r.id"
          + " left join wf_request_field f on f.request_type_id = r.request_type_id"
          + " and f.field_id = v.field_id"
          + " where r.company_id = ? and r.status = 'APPROVED'"
          + " and r.template_code in ('ANNUAL_LEAVE', 'UNPAID_LEAVE', 'STATUTORY_LEAVE',"
          + " 'LATE_EARLY', 'ATTENDANCE_EXPLANATION', 'OVERTIME', 'BUSINESS_TRIP')"
          + " and r.from_date <= ? and coalesce(r.to_date, r.from_date) >= ?"
          + " group by r.id, r.submitter_employee_id, r.template_code, r.from_date, r.to_date"
          + " order by r.from_date, r.id";

  private final JdbcTemplate jdbc;
  private final NamedParameterJdbcTemplate namedJdbc;

  ApprovedRequestReader(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
    this.namedJdbc = new NamedParameterJdbcTemplate(jdbc);
  }

  /** Approved requests of the company with a day in {@code [from, to]}, oldest first. */
  List<ApprovedRequest> read(UUID companyId, LocalDate from, LocalDate to) {
    return jdbc.query(SQL, ApprovedRequestReader::toRequest, companyId, to, from);
  }

  /** Open requests of the company with a day in {@code [from, to]}, oldest first. */
  List<PendingRequest> pending(UUID companyId, LocalDate from, LocalDate to) {
    return jdbc.query(
        "select id, submitter_employee_id, submitter_name, type_name, from_date,"
            + " coalesce(to_date, from_date) from wf_request where company_id = ?"
            + " and status in ('PENDING', 'IN_REVIEW') and from_date <= ?"
            + " and coalesce(to_date, from_date) >= ? order by from_date, submitted_at",
        (rs, i) ->
            new PendingRequest(
                rs.getObject(1, UUID.class),
                rs.getObject(2, UUID.class),
                rs.getString(3),
                rs.getString(4),
                rs.getObject(5, LocalDate.class),
                rs.getObject(6, LocalDate.class)),
        companyId,
        to,
        from);
  }

  /** Open requests across companies visible to {@code caller}, oldest submitted first (US-48). */
  PendingRequestsSummary pendingSummary(PendingRequestsQuery query, CallerAccess caller) {
    if (caller == null || query.companyIds() == null || query.companyIds().isEmpty()) {
      return new PendingRequestsSummary(false, 0, List.of());
    }
    boolean anyAccess =
        query.companyIds().stream()
            .anyMatch(cid ->
                caller.can(cid, Feature.REQUESTS, Action.VIEW)
                    || caller.can(cid, Feature.REQUESTS, Action.APPROVE));
    if (!anyAccess) {
      return new PendingRequestsSummary(false, 0, List.of());
    }

    String sql =
        "select r.id, r.company_id, r.submitter_employee_id, r.submitter_account_id,"
            + " r.submitter_unit_id, r.submitter_name, r.type_name, r.status,"
            + " r.from_date, r.to_date, r.submitted_at,"
            + " exists (select 1 from wf_request_approver a"
            + " where a.request_id = r.id and a.position = r.current_step"
            + " and a.account_id = :accountId) as waiting_for_caller"
            + " from wf_request r"
            + " where r.company_id in (:companyIds) and r.status in ('PENDING', 'IN_REVIEW')"
            + " order by r.submitted_at asc, r.id asc";
    MapSqlParameterSource params =
        new MapSqlParameterSource()
            .addValue("companyIds", query.companyIds())
            .addValue("accountId", caller.accountId());
    List<PendingRow> rows = namedJdbc.query(sql, params, ApprovedRequestReader::toPendingRow);
    return filterPendingRows(rows, query, caller);
  }

  private static PendingRequestsSummary filterPendingRows(
      List<PendingRow> rows, PendingRequestsQuery query, CallerAccess caller) {
    Set<UUID> unitFilter = query.unitFilter();
    int limit = Math.max(1, query.limit());
    long totalCount = 0;
    List<PendingRequestSummaryItem> items = new ArrayList<>();
    for (PendingRow row : rows) {
      if (!matchesUnitFilter(row.submitterUnitId(), unitFilter) || !canSeePendingRow(row, caller)) {
        continue;
      }
      totalCount++;
      if (items.size() < limit) {
        items.add(
            new PendingRequestSummaryItem(
                row.id(),
                row.submitterEmployeeId(),
                row.submitterName(),
                row.typeName(),
                row.status(),
                row.fromDate(),
                row.toDate(),
                row.submittedAt()));
      }
    }
    return new PendingRequestsSummary(true, totalCount, List.copyOf(items));
  }

  private static boolean matchesUnitFilter(UUID unitId, Set<UUID> unitFilter) {
    return unitFilter == null || unitFilter.isEmpty() || unitFilter.contains(unitId);
  }

  private static boolean canSeePendingRow(PendingRow row, CallerAccess caller) {
    if (caller.can(row.companyId(), Feature.REQUESTS, Action.VIEW)) {
      return caller.reaches(row.companyId(), row.submitterUnitId(), row.submitterAccountId());
    }
    if (caller.can(row.companyId(), Feature.REQUESTS, Action.APPROVE)) {
      return row.waitingForCaller();
    }
    return false;
  }

  private static PendingRow toPendingRow(ResultSet rs, int row) throws SQLException {
    Timestamp ts = rs.getTimestamp(11);
    Instant submittedAt = ts == null ? null : ts.toInstant();
    return new PendingRow(
        rs.getObject(1, UUID.class),
        rs.getObject(2, UUID.class),
        rs.getObject(3, UUID.class),
        rs.getObject(4, UUID.class),
        rs.getObject(5, UUID.class),
        rs.getString(6),
        rs.getString(7),
        rs.getString(8),
        rs.getObject(9, LocalDate.class),
        rs.getObject(10, LocalDate.class),
        submittedAt,
        rs.getBoolean(12));
  }

  private record PendingRow(
      UUID id,
      UUID companyId,
      UUID submitterEmployeeId,
      UUID submitterAccountId,
      UUID submitterUnitId,
      String submitterName,
      String typeName,
      String status,
      LocalDate fromDate,
      LocalDate toDate,
      Instant submittedAt,
      boolean waitingForCaller) {}

  private static ApprovedRequest toRequest(ResultSet rs, int row) throws SQLException {
    return new ApprovedRequest(
        rs.getObject(1, UUID.class),
        rs.getObject(2, UUID.class),
        rs.getString(3),
        rs.getObject(4, LocalDate.class),
        rs.getObject(5, LocalDate.class),
        half(rs.getString(7)),
        half(rs.getString(8)),
        rs.getString(6),
        number(rs.getString(9)));
  }

  private static Half half(String value) {
    if (RequestRules.MORNING.equals(value)) {
      return Half.MORNING;
    }
    return RequestRules.AFTERNOON.equals(value) ? Half.AFTERNOON : null;
  }

  private static BigDecimal number(String value) {
    if (value == null || value.isBlank()) {
      return null;
    }
    try {
      return new BigDecimal(value.strip().replace(',', '.'));
    } catch (NumberFormatException ex) {
      return null;
    }
  }
}
