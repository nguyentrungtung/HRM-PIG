package vn.hrmpig.workflow.internal.service;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import vn.hrmpig.workflow.WorkdayCalendarPort.Half;
import vn.hrmpig.workflow.WorkflowFacade.ApprovedRequest;
import vn.hrmpig.workflow.WorkflowFacade.PendingRequest;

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

  ApprovedRequestReader(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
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
