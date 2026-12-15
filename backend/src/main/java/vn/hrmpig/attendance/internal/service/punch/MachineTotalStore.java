package vn.hrmpig.attendance.internal.service.punch;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.attendance.internal.dto.MachineTotalResponse;
import vn.hrmpig.attendance.internal.service.punch.WiseEyeMatrixParser.MachineTotals;

/** Stores and reads the totals a Wise Eye timekeeper computed (table att_machine_total, AC8). */
@Component
class MachineTotalStore {

  private static final TypeReference<Map<String, BigDecimal>> TOTALS = new TypeReference<>() {};
  private static final String INSERT =
      "insert into att_machine_total (id, group_id, company_id, import_batch_id, employee_id,"
          + " attendance_code, employee_name, unit_label, period_from, period_to, totals,"
          + " position, created_at) values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?)";

  private final JdbcTemplate jdbc;
  private final JsonMapper json = JsonMapper.builder().build();

  MachineTotalStore(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  /** Writes one row per employee of a statement; {@code codeMap} keys are lower-case codes. */
  @SuppressWarnings("PMD.ExcessiveParameterList")
  void store(
      UUID groupId,
      UUID companyId,
      UUID batchId,
      LocalDate[] period,
      List<MachineTotals> totals,
      Map<String, UUID> codeMap) {
    Timestamp now = Timestamp.from(Instant.now());
    List<Object[]> rows = new ArrayList<>(totals.size());
    for (int i = 0; i < totals.size(); i++) {
      MachineTotals t = totals.get(i);
      rows.add(
          new Object[] {
            UUID.randomUUID(),
            groupId,
            companyId,
            batchId,
            codeMap.get(t.attendanceCode().toLowerCase(Locale.ROOT)),
            t.attendanceCode(),
            t.employeeName(),
            t.unit(),
            Date.valueOf(period[0]),
            Date.valueOf(period[1]),
            json.writeValueAsString(t.values()),
            i,
            now
          });
    }
    jdbc.batchUpdate(INSERT, rows);
  }

  /** Totals of one import, in file order. */
  List<MachineTotalResponse> ofBatch(UUID batchId) {
    return jdbc.query(
        "select employee_id, attendance_code, employee_name, unit_label, period_from, period_to,"
            + " totals::text from att_machine_total where import_batch_id = ? order by position",
        (rs, i) ->
            new MachineTotalResponse(
                rs.getObject(1, UUID.class),
                rs.getString(2),
                rs.getString(3),
                rs.getString(4),
                rs.getObject(5, LocalDate.class),
                rs.getObject(6, LocalDate.class),
                json.readValue(rs.getString(7), TOTALS)),
        batchId);
  }
}
