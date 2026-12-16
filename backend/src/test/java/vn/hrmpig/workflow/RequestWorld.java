package vn.hrmpig.workflow;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import vn.hrmpig.support.ApiClient;

/**
 * One company with a unit, a manager and a staff member over the real API, for the request tests
 * (TASK-028). The staff member's direct manager is the manager, so a template leave request goes to
 * the manager.
 */
final class RequestWorld {

  static final String PERIOD = "Từ ngày – đến ngày";
  static final String DAYS = "Số ngày nghỉ";
  static final String FROM_SESSION = "Từ buổi";
  static final String TO_SESSION = "Đến buổi";

  final WorkflowFixture fx;
  final JdbcTemplate owner;
  final UUID groupId;
  final String company;
  final String unit;
  final ApiClient hr;
  final WorkflowFixture.Person manager;
  final WorkflowFixture.Person staff;
  final ApiClient managerClient;
  final ApiClient staffClient;
  final String annualId;
  final String unpaidId;

  RequestWorld(WorkflowFixture fx, JdbcTemplate owner, UUID groupId) {
    this.fx = fx;
    this.owner = owner;
    this.groupId = groupId;
    company = fx.newCompany();
    unit = fx.newUnit(company, "Phòng Kinh doanh", null);
    hr = fx.userWithRole(company, "HR");
    manager = fx.newPerson(company, unit, "Lê Quản Lý", "Quản lý", null);
    staff = fx.newPerson(company, unit, "Nguyễn Nhân Viên", "Nhân viên", manager.id());
    managerClient = fx.login(manager.email());
    staffClient = fx.login(staff.email());
    annualId = fx.typeId(hr, company, "Nghỉ phép năm");
    unpaidId = fx.typeId(hr, company, "Nghỉ không lương");
  }

  /** Id of the field with this label of the type. */
  String fieldId(String typeId, String label) {
    JsonNode type = fx.read(hr.get("/api/v1/request-types/" + typeId));
    for (JsonNode field : type.get("fields")) {
      if (field.get("label").asString().equals(label)) {
        return field.get("id").asString();
      }
    }
    throw new AssertionError("no field " + label);
  }

  /** Body of a leave request of the type for {@code days} days from 2026-03-02. */
  String leaveBody(String typeId, String days) {
    Map<String, Object> values = new LinkedHashMap<>();
    values.put(fieldId(typeId, PERIOD), "2026-03-02/2026-03-03");
    values.put(fieldId(typeId, DAYS), days);
    return body(typeId, values);
  }

  String body(String typeId, Map<String, Object> values) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("requestTypeId", typeId);
    body.put("values", values);
    return fx.write(body);
  }

  /** Sends the body as {@code client} to the company. */
  HttpResponse<String> submit(ApiClient client, String body) {
    return client.post("/api/v1/companies/" + company + "/requests", body);
  }

  /** Sends a leave request as the staff member and expects 201. */
  JsonNode submitted(String typeId, String days) {
    HttpResponse<String> response = submit(staffClient, leaveBody(typeId, days));
    assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
    return fx.read(response);
  }

  /** Sets the leave of the employee in the year (test data, bypasses the API). */
  void setBalance(String employeeId, int year, String entitled, String used) {
    owner.update(
        "insert into lv_balance (id, group_id, company_id, employee_id, year, carried_over,"
            + " carried_over_used, adjusted, used, created_at, updated_at, version) values"
            + " (?::uuid, ?, ?::uuid, ?::uuid, ?, 0, 0, ?::numeric - 12.0, ?::numeric, now(),"
            + " now(), 0)",
        UUID.randomUUID().toString(),
        groupId,
        company,
        employeeId,
        year,
        entitled,
        used);
  }

  /** Days of the employee already deducted in the year. */
  double used(String employeeId, int year) {
    Double used =
        owner.queryForObject(
            "select coalesce(sum(carried_over_used + used), 0) from lv_balance where employee_id ="
                + " ?::uuid and year = ?",
            Double.class,
            employeeId,
            year);
    return used == null ? 0 : used;
  }
}
