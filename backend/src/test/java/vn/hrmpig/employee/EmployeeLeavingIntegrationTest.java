package vn.hrmpig.employee;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.employee.internal.service.LeavingScheduler;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.support.ApiClient;
import vn.hrmpig.support.HrFixture;
import vn.hrmpig.support.IntegrationTestSupport;

/** BR-41 (TASK-023, TASK-058): record and cancel the leaving of an employee; the daily job. */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
class EmployeeLeavingIntegrationTest extends IntegrationTestSupport {

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JsonMapper json;
  @Autowired private OrganizationFacade organization;
  @Autowired private LeavingScheduler scheduler;
  @MockitoBean private JavaMailSender mail;

  private HrFixture fx;
  private String company;
  private String unit;
  private String employee;
  private ApiClient hr;

  @BeforeEach
  void companyWithEmployee() {
    fx = new HrFixture(port, accounts, passwordEncoder, json, organization);
    company = fx.newCompany("L" + HrFixture.suffix().substring(0, 5));
    unit = fx.newUnit(company, "U" + HrFixture.suffix(), "Phòng");
    employee = fx.newEmployee(company, unit); // hired 2024-01-02
    hr = fx.userWithRole(company, "HR");
  }

  @AfterEach
  void close() {
    fx.close();
  }

  @Test
  void showsLeavingDate() {
    final String other = fx.newEmployee(company, unit);

    HttpResponse<String> recorded = leave(employee, "2026-04-30", "Nghỉ theo nguyện vọng");

    assertThat(recorded.statusCode()).as(recorded.body()).isEqualTo(204);
    JsonNode detail = fx.read(hr.get("/api/v1/employees/" + employee));
    assertThat(detail.get("leavingOn").asString()).isEqualTo("2026-04-30");
    assertThat(detail.get("leavingReason").asString()).isEqualTo("Nghỉ theo nguyện vọng");
    assertThat(detail.get("status").asString()).isEqualTo("ACTIVE");
    JsonNode rows = fx.read(hr.get("/api/v1/employees?companyId=" + company)).get("content");
    Map<String, JsonNode> byId = new LinkedHashMap<>();
    rows.forEach(r -> byId.put(r.get("id").asString(), r));
    assertThat(byId.get(employee).get("leavingOn").asString()).isEqualTo("2026-04-30");
    assertThat(byId.get(other).get("leavingOn").isNull()).isTrue();
  }

  @Test
  void rejectsLastDayBeforeHireDate() {
    HttpResponse<String> before = leave(employee, "2024-01-01", "Lý do");
    HttpResponse<String> blank = leave(employee, "2024-01-02", " ");
    HttpResponse<String> tooLong = leave(employee, "2024-01-02", "x".repeat(501));

    assertThat(before.statusCode()).isEqualTo(422);
    assertThat(before.body()).contains("EMPLOYEE_LEAVING_INVALID");
    assertThat(blank.statusCode()).isEqualTo(400);
    assertThat(tooLong.statusCode()).isEqualTo(400);
    assertThat(fx.read(hr.get("/api/v1/employees/" + employee)).get("leavingOn").isNull()).isTrue();
    assertThat(leave(employee, "2024-01-02", "Hết thử việc").statusCode()).isEqualTo(204);
  }

  @Test
  void cancelBeforeLastDayKeepsWorking() {
    leave(employee, "2026-04-30", "Lý do");

    HttpResponse<String> cancelled = hr.delete("/api/v1/employees/" + employee + "/leaving");
    scheduler.applyDue(LocalDate.of(2026, 5, 1));

    assertThat(cancelled.statusCode()).isEqualTo(204);
    JsonNode detail = fx.read(hr.get("/api/v1/employees/" + employee));
    assertThat(detail.get("leavingOn").isNull()).isTrue();
    assertThat(detail.get("status").asString()).isEqualTo("ACTIVE");
  }

  @Test
  void cannotCancelAfterLeft() {
    leave(employee, "2026-04-30", "Lý do");
    scheduler.applyDue(LocalDate.of(2026, 4, 30));
    assertThat(fx.read(hr.get("/api/v1/employees/" + employee)).get("status").asString())
        .isEqualTo("ACTIVE");

    scheduler.applyDue(LocalDate.of(2026, 5, 1));
    scheduler.applyDue(LocalDate.of(2026, 5, 1)); // a second run changes nothing
    HttpResponse<String> cancelled = hr.delete("/api/v1/employees/" + employee + "/leaving");
    HttpResponse<String> moved = leave(employee, "2026-05-31", "Lý do");

    assertThat(cancelled.statusCode()).isEqualTo(409);
    assertThat(cancelled.body()).contains("EMPLOYEE_LEAVING_NOT_CANCELLABLE");
    assertThat(moved.statusCode()).isEqualTo(409);
    JsonNode detail = fx.read(hr.get("/api/v1/employees/" + employee));
    assertThat(detail.get("status").asString()).isEqualTo("TERMINATED");
    assertThat(detail.get("leavingOn").asString()).isEqualTo("2026-04-30");
  }

  @Test
  void onlyEditorsRecordLeaving() {
    ApiClient staff = fx.userWithRole(company, "Nhân viên");

    HttpResponse<String> refused =
        staff.put(
            "/api/v1/employees/" + employee + "/leaving",
            fx.write(Map.of("lastDay", "2026-04-30", "reason", "Lý do")));

    assertThat(refused.statusCode()).isEqualTo(403);
    assertThat(staff.delete("/api/v1/employees/" + employee + "/leaving").statusCode())
        .isEqualTo(403);
  }

  private HttpResponse<String> leave(String id, String lastDay, String reason) {
    return hr.put(
        "/api/v1/employees/" + id + "/leaving",
        fx.write(Map.of("lastDay", lastDay, "reason", reason)));
  }
}
