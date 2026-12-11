package vn.hrmpig.workflow;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.identity.internal.entity.Account;
import vn.hrmpig.identity.internal.entity.AccountStatus;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.support.ApiClient;

/**
 * Companies, units, people and roles for the workflow tests, built over the real API (TASK-026).
 * One instance per test; {@link #close()} logs every client out.
 */
final class WorkflowFixture implements AutoCloseable {

  static final String PASSWORD = "workflow-test-password"; // test-only fixture, kit:allow-secret

  private final int port;
  private final JsonMapper json;
  private final AccountRepository accounts;
  private final PasswordEncoder passwordEncoder;
  private final UUID groupId;
  private final JdbcTemplate owner;
  private final List<ApiClient> clients = new ArrayList<>();
  final ApiClient admin;

  WorkflowFixture(
      int port,
      JsonMapper json,
      AccountRepository accounts,
      PasswordEncoder passwordEncoder,
      UUID groupId,
      JdbcTemplate owner) {
    this.port = port;
    this.json = json;
    this.accounts = accounts;
    this.passwordEncoder = passwordEncoder;
    this.groupId = groupId;
    this.owner = owner;
    this.admin = login(newAccount(true));
  }

  @Override
  public void close() {
    clients.forEach(ApiClient::close);
  }

  /** A new company (its template request types come with it). */
  String newCompany() {
    String code = "W" + suffix().substring(0, 5);
    HttpResponse<String> created =
        admin.post(
            "/api/v1/companies",
            "{\"code\":\"%s\",\"name\":\"Công ty %s\",\"employeeCodePrefix\":\"%s\"}"
                .formatted(code, code, code));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    return read(created).get("id").asString();
  }

  /** A unit under {@code parentId} ({@code null} = top level). */
  String newUnit(String companyId, String name, String parentId) {
    String parent = parentId == null ? "null" : "\"" + parentId + "\"";
    HttpResponse<String> created =
        admin.post(
            "/api/v1/companies/" + companyId + "/units",
            "{\"code\":\"%s\",\"name\":\"%s\",\"type\":\"DEPARTMENT\",\"parentId\":%s}"
                .formatted(suffix(), name, parent));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    return read(created).get("id").asString();
  }

  /** Sets the head of a unit. */
  void setHead(String companyId, String unitId, String employeeId) {
    JsonNode unit = null;
    for (JsonNode u : read(admin.get("/api/v1/companies/" + companyId + "/units"))) {
      if (u.get("id").asString().equals(unitId)) {
        unit = u;
      }
    }
    assertThat(unit).isNotNull();
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("code", unit.get("code").asString());
    body.put("name", unit.get("name").asString());
    body.put("type", unit.get("type").asString());
    body.put("headEmployeeId", employeeId);
    body.put("version", unit.get("version").asLong());
    HttpResponse<String> saved = admin.put("/api/v1/units/" + unitId, write(body));
    assertThat(saved.statusCode()).as(saved.body()).isEqualTo(200);
  }

  /**
   * A working employee of the unit with a login account holding {@code role} in the company.
   *
   * @return employee id and account e-mail
   */
  Person newPerson(
      String companyId, String unitId, String fullName, String role, String managerId) {
    String email = newAccount(false);
    assign(email, companyId, roleId(companyId, role));
    Map<String, Object> p = new LinkedHashMap<>();
    p.put("companyId", companyId);
    p.put("unitId", unitId);
    p.put("fullName", fullName);
    p.put("dateOfBirth", "1990-05-01");
    p.put("gender", "MALE");
    p.put("nationalId", nationalId());
    p.put("phone", "0912345678");
    p.put("email", email);
    p.put("hireDate", "2024-01-02");
    p.put("jobTitle", "Nhân viên");
    p.put("managerId", managerId);
    HttpResponse<String> created = admin.post("/api/v1/employees", write(p));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    return new Person(read(created).get("id").asString(), email);
  }

  /** A logged-in user holding {@code role} of the company, without an employee record. */
  ApiClient userWithRole(String companyId, String role) {
    String email = newAccount(false);
    assign(email, companyId, roleId(companyId, role));
    return login(email);
  }

  /** Logs in as an existing account. */
  ApiClient login(String email) {
    ApiClient client = new ApiClient(port).login(email, PASSWORD);
    clients.add(client);
    return client;
  }

  /** Id of the request type of the company with this name. */
  String typeId(ApiClient client, String companyId, String name) {
    for (JsonNode type : read(client.get("/api/v1/companies/" + companyId + "/request-types"))) {
      if (type.get("name").asString().equals(name)) {
        return type.get("id").asString();
      }
    }
    throw new AssertionError("no request type " + name);
  }

  JsonNode read(HttpResponse<String> response) {
    return json.readTree(response.body());
  }

  String write(Object body) {
    return json.writeValueAsString(body);
  }

  String newAccount(boolean systemAdmin) {
    String email = "wf-" + UUID.randomUUID() + "@example.com";
    Account account = new Account(email, passwordEncoder.encode(PASSWORD), AccountStatus.ACTIVE);
    if (systemAdmin) {
      account.grantSystemAdmin();
    }
    accounts.save(account);
    return email;
  }

  private void assign(String email, String companyId, String roleId) {
    owner.update(
        "insert into iam_role_assignment (id, group_id, company_id, account_id, role_id,"
            + " unit_id, created_at, updated_at, version) select ?::uuid, ?, ?::uuid, a.id,"
            + " ?::uuid, null, now(), now(), 0 from iam_account a where a.email = ?",
        UUID.randomUUID().toString(),
        groupId,
        companyId,
        roleId,
        email);
  }

  private String roleId(String companyId, String name) {
    for (JsonNode role : read(admin.get("/api/v1/companies/" + companyId + "/roles"))) {
      if (role.get("name").asString().equals(name)) {
        return role.get("id").asString();
      }
    }
    throw new AssertionError("no role " + name);
  }

  static String suffix() {
    return UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
  }

  private static String nationalId() {
    long digits = Math.floorMod(UUID.randomUUID().getLeastSignificantBits(), 1_000_000_000_000L);
    return String.format("%012d", digits);
  }

  /** An employee with a login account. */
  record Person(String id, String email) {}
}
