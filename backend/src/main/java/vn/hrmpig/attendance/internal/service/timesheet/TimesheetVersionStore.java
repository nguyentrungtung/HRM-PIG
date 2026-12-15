package vn.hrmpig.attendance.internal.service.timesheet;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.attendance.internal.dto.TimesheetResponse;
import vn.hrmpig.attendance.internal.dto.TimesheetVersionResponse;
import vn.hrmpig.attendance.internal.entity.Timesheet;

/** The versions of a month, one per close, with the whole sheet as closed (TASK-036 AC32). */
@Component
class TimesheetVersionStore {

  private static final String SELECT =
      "select number, closed_at, closed_by_name, close_reason, reopened_at, reopened_by_name,"
          + " reopen_reason, snapshot::text from att_timesheet_version where timesheet_id = ?";

  private final JdbcTemplate jdbc;
  private final JsonMapper json = JsonMapper.builder().build();

  TimesheetVersionStore(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  /** Keeps version {@code number} of {@code timesheet}, closed with {@code sheet}. */
  void add(Timesheet timesheet, int number, String closeReason, TimesheetResponse sheet) {
    jdbc.update(
        "insert into att_timesheet_version (id, group_id, company_id, timesheet_id, number,"
            + " closed_at, closed_by_name, close_reason, snapshot)"
            + " values (?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb)",
        UUID.randomUUID(),
        timesheet.getGroupId(),
        timesheet.getCompanyId(),
        timesheet.getId(),
        number,
        Timestamp.from(timesheet.getClosedAt()),
        timesheet.getClosedByName(),
        closeReason,
        json.writeValueAsString(sheet));
  }

  /** Records on the latest version who reopened the month, when and why. */
  void reopened(UUID timesheetId, int number, Instant at, String byName, String reason) {
    jdbc.update(
        "update att_timesheet_version set reopened_at = ?, reopened_by_name = ?,"
            + " reopen_reason = ? where timesheet_id = ? and number = ?",
        Timestamp.from(at),
        byName,
        reason,
        timesheetId,
        number);
  }

  /** The versions, newest first, without their sheets. */
  List<TimesheetVersionResponse> list(UUID timesheetId) {
    return jdbc.query(SELECT + " order by number desc", (rs, i) -> read(rs, false), timesheetId);
  }

  /** Version {@code number} with its sheet. */
  Optional<TimesheetVersionResponse> get(UUID timesheetId, int number) {
    return jdbc
        .query(SELECT + " and number = ?", (rs, i) -> read(rs, true), timesheetId, number)
        .stream()
        .findFirst();
  }

  private TimesheetVersionResponse read(ResultSet rs, boolean withSheet) throws SQLException {
    Timestamp reopenedAt = rs.getTimestamp(5);
    return new TimesheetVersionResponse(
        rs.getInt(1),
        rs.getTimestamp(2).toInstant(),
        rs.getString(3),
        rs.getString(4),
        reopenedAt == null ? null : reopenedAt.toInstant(),
        rs.getString(6),
        rs.getString(7),
        withSheet ? json.readValue(rs.getString(8), TimesheetResponse.class) : null);
  }
}
