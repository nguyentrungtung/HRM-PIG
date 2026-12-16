package vn.hrmpig.attendance.internal.service.timesheet;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.attendance.internal.entity.Timesheet;
import vn.hrmpig.attendance.internal.service.timesheet.DayResult.Flag;

/** Reads and writes the days of a timesheet (table att_timesheet_day) in bulk. */
@Component
class TimesheetDayStore {

  /**
   * A day HR set by hand (AC17).
   *
   * @param codes one code per session, morning first
   * @param lateMinutes late minutes as given
   * @param earlyMinutes early minutes as given
   * @param reason why
   * @param byName who
   * @param at when
   */
  record Manual(
      List<String> codes,
      int lateMinutes,
      int earlyMinutes,
      String reason,
      String byName,
      Instant at) {

    /** Copies the codes. */
    Manual {
      codes = List.copyOf(codes);
    }
  }

  /**
   * One stored day.
   *
   * @param id row id
   * @param employeeId the employee
   * @param date the day
   * @param result the day's values
   * @param overtimeHours approved overtime hours
   * @param manual the hand-set value, or null
   * @param applyLeave HR ticked "Áp dụng phép" (AC18)
   * @param leaveApplied annual leave days taken from the balance when the month was closed
   */
  record StoredDay(
      UUID id,
      UUID employeeId,
      LocalDate date,
      DayResult result,
      BigDecimal overtimeHours,
      Manual manual,
      boolean applyLeave,
      BigDecimal leaveApplied) {}

  /**
   * A day to write.
   *
   * @param employeeId the employee
   * @param date the day
   * @param result the day's values
   * @param overtimeHours approved overtime hours
   */
  record DayRow(UUID employeeId, LocalDate date, DayResult result, BigDecimal overtimeHours) {}

  private static final TypeReference<Map<String, BigDecimal>> UNITS = new TypeReference<>() {};
  private static final String COLUMNS =
      "symbol, standard_units, work_units, absent_units, absence_units, late_minutes,"
          + " early_minutes, late_stay_minutes, late_bucket, ot_hours, missing_data, flags,"
          + " holiday_units";
  private static final String UPSERT =
      "insert into att_timesheet_day (id, group_id, company_id, timesheet_id, employee_id,"
          + " work_date, "
          + COLUMNS
          + ") values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?, ?, ?, ?, ?,"
          + " string_to_array(?, ',')::varchar(20)[], ?)"
          + " on conflict (timesheet_id, employee_id, work_date) do update set"
          + " symbol = excluded.symbol, standard_units = excluded.standard_units,"
          + " work_units = excluded.work_units, absent_units = excluded.absent_units,"
          + " absence_units = excluded.absence_units, late_minutes = excluded.late_minutes,"
          + " early_minutes = excluded.early_minutes,"
          + " late_stay_minutes = excluded.late_stay_minutes, late_bucket = excluded.late_bucket,"
          + " ot_hours = excluded.ot_hours, missing_data = excluded.missing_data,"
          + " flags = excluded.flags, holiday_units = excluded.holiday_units";
  private static final String SELECT =
      "select id, employee_id, work_date, symbol, standard_units, work_units, absent_units,"
          + " absence_units::text, late_minutes, early_minutes, late_stay_minutes, late_bucket,"
          + " ot_hours, missing_data, array_to_string(flags, ','),"
          + " array_to_string(manual_codes, ','), manual_late, manual_early, manual_reason,"
          + " manual_by_name, manual_at, holiday_units, apply_leave, leave_applied"
          + " from att_timesheet_day";

  private final JdbcTemplate jdbc;
  private final JsonMapper json = JsonMapper.builder().build();

  TimesheetDayStore(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  /** Days of a timesheet, by employee then date. */
  List<StoredDay> days(UUID timesheetId) {
    return jdbc.query(
        SELECT + " where timesheet_id = ? order by employee_id, work_date",
        (rs, i) -> read(rs),
        timesheetId);
  }

  /** Days of one employee in a timesheet, by date. */
  List<StoredDay> days(UUID timesheetId, UUID employeeId) {
    return jdbc.query(
        SELECT + " where timesheet_id = ? and employee_id = ? order by work_date",
        (rs, i) -> read(rs),
        timesheetId,
        employeeId);
  }

  /**
   * Writes {@code rows} over the stored values; hand-set codes and reasons stay. Days of employees
   * not in {@code employees} are removed (they no longer work in the month); {@code null} removes
   * nobody.
   */
  void write(Timesheet timesheet, Set<UUID> employees, List<DayRow> rows) {
    if (employees == null) {
      upsert(timesheet, rows);
      return;
    }
    List<StoredDay> stored = days(timesheet.getId());
    List<UUID> gone =
        stored.stream()
            .map(StoredDay::employeeId)
            .filter(e -> !employees.contains(e))
            .distinct()
            .toList();
    for (UUID employee : gone) {
      jdbc.update(
          "delete from att_timesheet_day where timesheet_id = ? and employee_id = ?",
          timesheet.getId(),
          employee);
    }
    upsert(timesheet, rows);
  }

  private void upsert(Timesheet timesheet, List<DayRow> rows) {
    List<Object[]> args = new ArrayList<>(rows.size());
    for (DayRow row : rows) {
      args.add(upsertArgs(timesheet, row));
    }
    jdbc.batchUpdate(UPSERT, args);
  }

  /** Writes one day with its hand-set value, or clears that value when {@code manual} is null. */
  void writeManual(Timesheet timesheet, DayRow row, Manual manual) {
    jdbc.update(UPSERT, upsertArgs(timesheet, row));
    jdbc.update(
        "update att_timesheet_day set manual_codes = string_to_array(?, ',')::varchar(20)[],"
            + " manual_late = ?, manual_early = ?, manual_reason = ?, manual_by_name = ?,"
            + " manual_at = ? where timesheet_id = ? and employee_id = ? and work_date = ?",
        manual == null ? null : String.join(",", manual.codes()),
        manual == null ? null : manual.lateMinutes(),
        manual == null ? null : manual.earlyMinutes(),
        manual == null ? null : manual.reason(),
        manual == null ? null : manual.byName(),
        manual == null ? null : Timestamp.from(manual.at()),
        timesheet.getId(),
        row.employeeId(),
        Date.valueOf(row.date()));
  }

  /** Ticks or unticks "Áp dụng phép" on one day (AC18). */
  void markApplyLeave(UUID timesheetId, UUID employeeId, LocalDate date, boolean apply) {
    jdbc.update(
        "update att_timesheet_day set apply_leave = ? where timesheet_id = ? and employee_id = ?"
            + " and work_date = ?",
        apply,
        timesheetId,
        employeeId,
        Date.valueOf(date));
  }

  /**
   * Records the leave days taken from the balance for one day at close, and the part of them that
   * came from carry-over (both 0 when reopened).
   */
  void markLeaveApplied(UUID dayId, BigDecimal days, BigDecimal fromCarryOver) {
    jdbc.update(
        "update att_timesheet_day set leave_applied = ?, leave_applied_carry = ? where id = ?",
        days,
        fromCarryOver,
        dayId);
  }

  /** Carry-over days closing took, by employee, for an exact refund on reopen. */
  Map<UUID, BigDecimal> carryApplied(UUID timesheetId) {
    Map<UUID, BigDecimal> carry = new HashMap<>();
    jdbc.query(
        "select employee_id, sum(leave_applied_carry) from att_timesheet_day"
            + " where timesheet_id = ? group by employee_id",
        rs -> {
          carry.put(rs.getObject(1, UUID.class), rs.getBigDecimal(2));
        },
        timesheetId);
    return carry;
  }

  private Object[] upsertArgs(Timesheet timesheet, DayRow row) {
    DayResult r = row.result();
    Map<String, BigDecimal> absence =
        r.absenceUnits().entrySet().stream()
            .collect(Collectors.toMap(e -> e.getKey().name(), Map.Entry::getValue));
    return new Object[] {
      UUID.randomUUID(),
      timesheet.getGroupId(),
      timesheet.getCompanyId(),
      timesheet.getId(),
      row.employeeId(),
      Date.valueOf(row.date()),
      r.symbol(),
      r.standardUnits(),
      r.workUnits(),
      r.absentUnits(),
      json.writeValueAsString(absence),
      r.lateMinutes(),
      r.earlyMinutes(),
      r.lateStayMinutes(),
      r.lateBucket(),
      row.overtimeHours() == null ? BigDecimal.ZERO : row.overtimeHours(),
      r.missingData(),
      r.flags().stream().map(Enum::name).sorted().collect(Collectors.joining(",")),
      r.holidayUnits()
    };
  }

  private StoredDay read(ResultSet rs) throws SQLException {
    Map<AbsenceKind, BigDecimal> absence = new EnumMap<>(AbsenceKind.class);
    json.readValue(rs.getString(8), UNITS)
        .forEach((kind, units) -> AbsenceKind.byName(kind).ifPresent(k -> absence.put(k, units)));
    Set<Flag> flags = EnumSet.noneOf(Flag.class);
    String flagText = rs.getString(15);
    if (flagText != null && !flagText.isEmpty()) {
      Arrays.stream(flagText.split(",")).map(Flag::valueOf).forEach(flags::add);
    }
    DayResult result =
        new DayResult(
            rs.getString(4),
            rs.getBigDecimal(5),
            rs.getBigDecimal(6),
            absence,
            rs.getBigDecimal(7),
            rs.getInt(9),
            rs.getInt(10),
            rs.getInt(11),
            rs.getInt(12),
            rs.getBoolean(14),
            flags,
            rs.getBigDecimal(22));
    String codes = rs.getString(16);
    Manual manual =
        codes == null
            ? null
            : new Manual(
                List.of(codes.split(",")),
                rs.getInt(17),
                rs.getInt(18),
                rs.getString(19),
                rs.getString(20),
                rs.getTimestamp(21).toInstant());
    return new StoredDay(
        rs.getObject(1, UUID.class),
        rs.getObject(2, UUID.class),
        rs.getObject(3, LocalDate.class),
        result,
        rs.getBigDecimal(13),
        manual,
        rs.getBoolean(23),
        rs.getBigDecimal(24));
  }
}
