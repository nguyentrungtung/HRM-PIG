package vn.hrmpig.employee;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.crypto.password.PasswordEncoder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.employee.internal.service.assignment.TransferScheduler;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.support.ApiClient;
import vn.hrmpig.support.HrFixture;
import vn.hrmpig.support.IntegrationTestSupport;

/** US-04, FR-05, FR-06 (TASK-018 TC-06…TC-10): transfers and concurrent posts over HTTP. */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false"
    })
class AssignmentIntegrationTest extends IntegrationTestSupport {

  private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
  private static final LocalDate TODAY = LocalDate.now(VN_ZONE);

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JsonMapper json;
  @Autowired private OrganizationFacade organization;
  @Autowired private TransferScheduler scheduler;

  private HrFixture fx;
  private String company;
  private String accounting;
  private String sales;
  private String employee;
  private ApiClient hr;

  @BeforeEach
  void companyWithEmployee() {
    fx = new HrFixture(port, accounts, passwordEncoder, json, organization);
    company = fx.newCompany("C" + HrFixture.suffix().substring(0, 5));
    accounting = fx.newUnit(company, "KT" + HrFixture.suffix(), "Kế toán");
    sales = fx.newUnit(company, "KD" + HrFixture.suffix(), "Kinh doanh");
    employee = fx.newEmployee(company, accounting);
    hr = fx.userWithRole(company, "HR");
  }

  @AfterEach
  void close() {
    fx.close();
  }

  @Test
  void futureTransferAppliesOnEffectiveDateAndKeepsHistory() {
    LocalDate effective = TODAY.plusDays(10);

    HttpResponse<String> transfer = transfer(effective, sales, "Chuyên viên kinh doanh");

    assertThat(transfer.statusCode()).as(transfer.body()).isEqualTo(201);
    assertThat(unitOf(employee)).as("not yet").isEqualTo(accounting);
    assertThat(statuses()).containsExactly("CURRENT", "PENDING");

    scheduler.applyDueTransfers(effective.minusDays(1));
    assertThat(unitOf(employee)).isEqualTo(accounting);
    scheduler.applyDueTransfers(effective);
    scheduler.applyDueTransfers(effective); // a second run changes nothing

    assertThat(unitOf(employee)).isEqualTo(sales);
    JsonNode record = fx.read(hr.get("/api/v1/employees/" + employee));
    assertThat(record.get("jobTitle").asString()).isEqualTo("Chuyên viên kinh doanh");
    List<JsonNode> history = history();
    assertThat(history).hasSize(2);
    assertThat(history.get(0).get("unitId").asString()).isEqualTo(accounting);
    assertThat(history.get(0).get("unitName").asString()).isEqualTo("Kế toán");
    assertThat(history.get(0).get("startDate").asString()).isEqualTo("2024-01-02");
    assertThat(history.get(0).get("endDate").asString())
        .isEqualTo(effective.minusDays(1).toString());
    assertThat(history.get(1).get("unitId").asString()).isEqualTo(sales);
    assertThat(history.get(1).get("kind").asString()).isEqualTo("PRIMARY");
  }

  @Test
  void transferDateRulesAndCancel() {
    assertThat(transfer(LocalDate.parse("2024-01-02"), sales, "NV").statusCode())
        .as("not after the start of the current row")
        .isEqualTo(422);
    HttpResponse<String> past = transfer(TODAY.minusDays(5), sales, "NV");
    assertThat(past.statusCode()).as(past.body()).isEqualTo(201);
    assertThat(unitOf(employee)).as("past date applies at once").isEqualTo(sales);
    HttpResponse<String> before = transfer(TODAY.minusDays(6), accounting, "NV");
    assertThat(before.statusCode()).isEqualTo(422);
    assertThat(before.body()).contains("EMPLOYEE_TRANSFER_DATE");

    String pending =
        fx.read(transfer(TODAY.plusDays(30), accounting, "Kế toán viên")).get("id").asString();
    HttpResponse<String> second = transfer(TODAY.plusDays(40), accounting, "Kế toán trưởng");
    assertThat(second.statusCode()).isEqualTo(409);
    assertThat(second.body()).contains("EMPLOYEE_TRANSFER_PENDING");

    assertThat(hr.delete("/api/v1/assignments/" + pending).statusCode()).isEqualTo(204);
    assertThat(statuses()).containsExactly("ENDED", "CURRENT");
    assertThat(history().get(1).get("endDate").isNull()).as("reopened").isTrue();
    String current = history().get(1).get("id").asString();
    assertThat(hr.delete("/api/v1/assignments/" + current).statusCode())
        .as("only a pending transfer can be cancelled")
        .isEqualTo(422);

    HttpResponse<String> deleted = fx.admin().delete("/api/v1/units/" + accounting);
    assertThat(deleted.statusCode()).as("a unit in the history stays").isEqualTo(409);
    assertThat(deleted.body()).contains("UNIT_HAS_EMPLOYEES");
  }

  @Test
  void futureHireKeepsItsFirstPost() {
    Map<String, Object> profile =
        HrFixture.profile(company, accounting, HrFixture.nationalId(), HrFixture.email());
    profile.put("hireDate", TODAY.plusDays(20).toString());
    String hired =
        fx.read(fx.admin().post("/api/v1/employees", fx.write(profile))).get("id").asString();
    String first =
        fx.read(hr.get("/api/v1/employees/" + hired + "/assignments")).get(0).get("id").asString();

    assertThat(hr.delete("/api/v1/assignments/" + first).statusCode())
        .as("the first post follows the hire date")
        .isEqualTo(422);
    HttpResponse<String> moved =
        hr.post(
            "/api/v1/employees/" + hired + "/transfers",
            fx.write(transferBody(TODAY.plusDays(40), sales, "NV")));
    assertThat(moved.statusCode()).as(moved.body()).isEqualTo(201);
  }

  @Test
  void concurrentPostOnlyInSameCompany() {
    String other = fx.newCompany("C" + HrFixture.suffix().substring(0, 5));
    String otherUnit = fx.newUnit(other, "U" + HrFixture.suffix(), "Phòng khác");

    HttpResponse<String> foreign = concurrent(otherUnit, TODAY, null);
    HttpResponse<String> local = concurrent(sales, TODAY, TODAY.plusMonths(6));

    assertThat(foreign.statusCode()).isEqualTo(422);
    assertThat(foreign.body()).contains("EMPLOYEE_ASSIGNMENT_COMPANY");
    assertThat(local.statusCode()).as(local.body()).isEqualTo(201);
    assertThat(unitOf(employee)).as("primary unit unchanged").isEqualTo(accounting);
    JsonNode post = fx.read(local);
    assertThat(post.get("kind").asString()).isEqualTo("CONCURRENT");

    Map<String, Object> end = new LinkedHashMap<>();
    end.put("endDate", TODAY.plusDays(1).toString());
    end.put("version", post.get("version").asLong());
    HttpResponse<String> ended =
        hr.put("/api/v1/assignments/" + post.get("id").asString(), fx.write(end));
    assertThat(ended.statusCode()).as(ended.body()).isEqualTo(200);
    assertThat(fx.read(ended).get("endDate").asString()).isEqualTo(TODAY.plusDays(1).toString());
    owner().update("update emp_employee set status = 'TERMINATED' where id = ?::uuid", employee);
    HttpResponse<String> leaver = concurrent(sales, TODAY, null);
    assertThat(leaver.statusCode()).as("only working employees").isEqualTo(422);
    assertThat(transfer(TODAY, sales, "NV").statusCode()).isEqualTo(422);
  }

  @Test
  void profileEditCannotMoveEmployee() {
    JsonNode e = fx.read(hr.get("/api/v1/employees/" + employee));
    Map<String, Object> body =
        HrFixture.profile(
            company, sales, e.get("nationalId").asString(), e.get("email").asString());
    body.put("version", e.get("version").asLong());

    HttpResponse<String> moved = hr.put("/api/v1/employees/" + employee, fx.write(body));

    assertThat(moved.statusCode()).isEqualTo(422);
    assertThat(moved.body()).contains("EMPLOYEE_TRANSFER_REQUIRED");
    body.put("unitId", accounting);
    body.put("fullName", "Nguyễn Văn Bình");
    assertThat(hr.put("/api/v1/employees/" + employee, fx.write(body)).statusCode()).isEqualTo(200);
    assertThat(history()).hasSize(1);
  }

  @Test
  void rightsAndOwnHistory() {
    ApiClient manager = fx.userWithRole(company, "Quản lý");
    assertThat(
            manager
                .post(
                    "/api/v1/employees/" + employee + "/transfers",
                    fx.write(transferBody(TODAY, sales, "NV")))
                .statusCode())
        .isIn(403, 404);

    String email = HrFixture.email();
    fx.accountWithEmail(email);
    HttpResponse<String> created =
        fx.admin()
            .post(
                "/api/v1/employees",
                fx.write(HrFixture.profile(company, accounting, HrFixture.nationalId(), email)));
    String own = fx.read(created).get("id").asString();
    ApiClient self = fx.login(email);

    HttpResponse<String> mine = self.get("/api/v1/employees/me/assignments");

    assertThat(mine.statusCode()).as(mine.body()).isEqualTo(200);
    assertThat(fx.read(mine)).hasSize(1);
    assertThat(fx.read(mine).get(0).get("employeeId").asString()).isEqualTo(own);
    assertThat(self.get("/api/v1/employees/" + employee + "/assignments").statusCode())
        .isIn(403, 404);
  }

  // ---------------------------------------------------------------- helpers

  private HttpResponse<String> transfer(LocalDate date, String unit, String title) {
    return hr.post(
        "/api/v1/employees/" + employee + "/transfers", fx.write(transferBody(date, unit, title)));
  }

  private static Map<String, Object> transferBody(LocalDate date, String unit, String title) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("effectiveDate", date.toString());
    body.put("unitId", unit);
    body.put("jobTitle", title);
    return body;
  }

  private HttpResponse<String> concurrent(String unit, LocalDate start, LocalDate end) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("unitId", unit);
    body.put("jobTitle", "Kiêm nhiệm");
    body.put("startDate", start.toString());
    body.put("endDate", end == null ? null : end.toString());
    return hr.post("/api/v1/employees/" + employee + "/concurrent-posts", fx.write(body));
  }

  private String unitOf(String id) {
    return fx.read(hr.get("/api/v1/employees/" + id)).get("unitId").asString();
  }

  private List<JsonNode> history() {
    HttpResponse<String> listed = hr.get("/api/v1/employees/" + employee + "/assignments");
    assertThat(listed.statusCode()).as(listed.body()).isEqualTo(200);
    List<JsonNode> rows = new ArrayList<>();
    fx.read(listed).forEach(rows::add);
    return rows;
  }

  private List<String> statuses() {
    return history().stream().map(r -> r.get("status").asString()).toList();
  }

  /** Table owner: bypasses RLS to set up states the API does not offer. */
  private static JdbcTemplate owner() {
    return new JdbcTemplate(
        new DriverManagerDataSource(
            POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
  }
}
