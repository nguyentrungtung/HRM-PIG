package vn.hrmpig.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.identity.internal.entity.Account;
import vn.hrmpig.identity.internal.entity.AccountStatus;
import vn.hrmpig.identity.internal.repository.AccountRepository;

/** Shared API fixture helpers for TASK-030 workflow and notification integration tests. */
public final class WorkflowNotificationFixture implements AutoCloseable {

  /** Test password shared across TASK-030 integration test accounts. */
  public static final String PASSWORD = "task030-test-password"; // kit:allow-secret

  private final int port;
  private final JsonMapper json;
  private final AccountRepository accounts;
  private final PasswordEncoder passwordEncoder;
  private final UUID groupId;
  private final JdbcTemplate owner;
  private final AtomicLong seq;
  private final String prefix;
  private final List<ApiClient> clients = new ArrayList<>();

  /** System administrator client created on fixture initialization. */
  public final ApiClient admin;

  /** Creates a fixture scoped to a dedicated {@code SEQ} counter and e-mail {@code prefix}. */
  @SuppressWarnings("PMD.ExcessiveParameterList")
  public WorkflowNotificationFixture(
      int port,
      JsonMapper json,
      AccountRepository accounts,
      PasswordEncoder passwordEncoder,
      UUID groupId,
      JdbcTemplate owner,
      AtomicLong seq,
      String prefix) {
    this.port = port;
    this.json = json;
    this.accounts = accounts;
    this.passwordEncoder = passwordEncoder;
    this.groupId = groupId;
    this.owner = owner;
    this.seq = seq;
    this.prefix = prefix;
    this.admin = login(newAccount(true));
  }

  @Override
  public void close() {
    clients.forEach(ApiClient::close);
    clients.clear();
  }

  /** Creates a persisted active login account and returns its e-mail. */
  public String newAccount(boolean systemAdmin) {
    long n = seq.incrementAndGet();
    String email = prefix + "-acc-" + n + "-" + UUID.randomUUID() + "@example.com";
    Account account = new Account(email, passwordEncoder.encode(PASSWORD), AccountStatus.ACTIVE);
    if (systemAdmin) {
      account.grantSystemAdmin();
    }
    accounts.saveAndFlush(account);
    return email;
  }

  /** Logs in as {@code email} using {@link #PASSWORD} and tracks the client for cleanup. */
  public ApiClient login(String email) {
    ApiClient client = new ApiClient(port).login(email, PASSWORD);
    clients.add(client);
    return client;
  }

  /** Creates a company and returns its UUID string. */
  public String newCompany(String codePrefix) {
    long n = seq.incrementAndGet();
    String code = codePrefix + String.format("%05d", n % 100_000L);
    HttpResponse<String> created =
        admin.post(
            "/api/v1/companies",
            write(
                Map.of(
                    "code", code,
                    "name", "Công ty " + code,
                    "employeeCodePrefix", code)));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    return read(created).get("id").asString();
  }

  /** Creates a top-level department unit inside {@code companyId}. */
  public String newUnit(String companyId, String name) {
    return newUnit(companyId, name, null);
  }

  /** Creates a department unit inside {@code companyId}, optionally under {@code parentId}. */
  public String newUnit(String companyId, String name, String parentId) {
    long n = seq.incrementAndGet();
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("code", "U" + (n % 1_000_000L));
    body.put("name", name);
    body.put("type", "DEPARTMENT");
    if (parentId != null) {
      body.put("parentId", parentId);
    }
    HttpResponse<String> created =
        admin.post("/api/v1/companies/" + companyId + "/units", write(body));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    return read(created).get("id").asString();
  }

  /** Creates a working employee with a login account holding {@code role}. */
  public Person newPerson(
      String companyId, String unitId, String fullName, String role, String managerId) {
    return createPerson(companyId, unitId, fullName, role, managerId, true, null);
  }

  /** Creates an employee with a login account holding {@code role}, optionally resigned. */
  public Person newPerson(
      String companyId, String unitId, String fullName, String role, boolean working) {
    return createPerson(companyId, unitId, fullName, role, null, working, null);
  }

  /** Creates an employee holding a unit-scoped role {@code roleId} on {@code unitId}. */
  public Person newUnitScopedPerson(
      String companyId, String unitId, String fullName, String roleId) {
    return createPerson(companyId, unitId, fullName, "HR", null, true, roleId);
  }

  private Person createPerson(
      String companyId,
      String unitId,
      String fullName,
      String role,
      String managerId,
      boolean working,
      String unitScopedRoleId) {
    long n = seq.incrementAndGet();
    String email = prefix + "-emp-" + n + "-" + UUID.randomUUID() + "@example.com";
    Account account =
        accounts.saveAndFlush(
            new Account(email, passwordEncoder.encode(PASSWORD), AccountStatus.ACTIVE));
    if (unitScopedRoleId != null) {
      assign(account.getId().toString(), companyId, unitScopedRoleId, unitId);
    } else {
      assign(account.getId().toString(), companyId, roleId(companyId, role), null);
    }
    Map<String, Object> empBody = new LinkedHashMap<>();
    empBody.put("companyId", companyId);
    empBody.put("unitId", unitId);
    empBody.put("fullName", fullName);
    empBody.put("dateOfBirth", "1991-04-01");
    empBody.put("gender", "MALE");
    empBody.put("nationalId", String.format("%012d", n));
    empBody.put("phone", "0912345678");
    empBody.put("email", email);
    empBody.put("hireDate", "2024-01-02");
    empBody.put("jobTitle", role);
    if (managerId != null) {
      empBody.put("managerId", managerId);
    }
    HttpResponse<String> created = admin.post("/api/v1/employees", write(empBody));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    String empId = read(created).get("id").asString();
    if (!working) {
      assertThat(
              admin
                  .put(
                      "/api/v1/employees/" + empId + "/leaving",
                      write(Map.of("lastDay", "2024-06-01", "reason", "Resigned")))
                  .statusCode())
          .isEqualTo(204);
    }
    return new Person(empId, account.getId().toString(), email);
  }

  /** Creates and logs in an account holding {@code role} without an employee record. */
  public ApiClient userWithRole(String companyId, String role) {
    long n = seq.incrementAndGet();
    String email = prefix + "-role-" + n + "-" + UUID.randomUUID() + "@example.com";
    Account account =
        accounts.saveAndFlush(
            new Account(email, passwordEncoder.encode(PASSWORD), AccountStatus.ACTIVE));
    assign(account.getId().toString(), companyId, roleId(companyId, role), null);
    return login(email);
  }

  /** Assigns a company-wide or unit-scoped role to {@code accountId} via direct test SQL setup. */
  public void assign(String accountId, String companyId, String roleId, String unitId) {
    owner.update(
        "insert into iam_role_assignment (id, group_id, company_id, account_id, role_id,"
            + " unit_id, created_at, updated_at, version) values (?::uuid, ?, ?::uuid, ?::uuid,"
            + " ?::uuid, ?::uuid, now(), now(), 0)",
        UUID.randomUUID().toString(),
        groupId,
        companyId,
        accountId,
        roleId,
        unitId);
  }

  /** Finds the UUID of role {@code name} inside {@code companyId}. */
  public String roleId(String companyId, String name) {
    for (JsonNode r : read(admin.get("/api/v1/companies/" + companyId + "/roles"))) {
      if (name.equals(r.get("name").asString())) {
        return r.get("id").asString();
      }
    }
    throw new AssertionError("Missing role: " + name);
  }

  /** Creates a SELF-scoped custom role inside {@code companyId} with {@code permissions}. */
  public String createSelfRole(
      String companyId, String name, List<Map<String, String>> permissions) {
    HttpResponse<String> created =
        admin.post(
            "/api/v1/companies/" + companyId + "/roles",
            write(
                Map.of(
                    "name",
                    name,
                    "scope",
                    "SELF",
                    "viewSensitive",
                    false,
                    "permissions",
                    permissions)));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    return read(created).get("id").asString();
  }

  /** Finds the UUID of request type {@code name} inside {@code companyId}. */
  public String typeId(ApiClient client, String companyId, String name) {
    for (JsonNode type : read(client.get("/api/v1/companies/" + companyId + "/request-types"))) {
      if (type.get("name").asString().equals(name)) {
        return type.get("id").asString();
      }
    }
    throw new AssertionError("Missing type: " + name);
  }

  /** Finds the UUID of form field {@code label} on {@code typeId}. */
  public String fieldId(ApiClient client, String typeId, String label) {
    JsonNode type = read(client.get("/api/v1/request-types/" + typeId));
    for (JsonNode f : type.get("fields")) {
      if (f.get("label").asString().equals(label)) {
        return f.get("id").asString();
      }
    }
    throw new AssertionError("Missing field: " + label);
  }

  /** Creates and activates a 2-step employee approval request type. */
  public String createTwoStepType(String companyId, String emp1, String emp2) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("name", "Đơn 2 bước " + UUID.randomUUID().toString().substring(0, 6));
    body.put("description", "Kiểm thử 2 bước");
    body.put(
        "fields",
        List.of(
            Map.of("label", "Nội dung", "type", "TEXT", "required", false, "options", List.of())));
    body.put(
        "steps",
        List.of(
            Map.of("approverKind", "EMPLOYEE", "approverEmployeeId", emp1),
            Map.of("approverKind", "EMPLOYEE", "approverEmployeeId", emp2)));
    HttpResponse<String> created =
        admin.post("/api/v1/companies/" + companyId + "/request-types", write(body));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    String id = read(created).get("id").asString();
    long version = read(created).get("version").asLong();
    HttpResponse<String> activated =
        admin.post("/api/v1/request-types/" + id + "/activate", "{\"version\":" + version + "}");
    assertThat(activated.statusCode()).as(activated.body()).isEqualTo(200);
    return id;
  }

  /** Submits an unpaid leave request with default date range and day count. */
  public JsonNode submitLeave(ApiClient client, String companyId, String typeId) {
    String periodId = fieldId(admin, typeId, "Từ ngày – đến ngày");
    String daysId = fieldId(admin, typeId, "Số ngày nghỉ");
    Map<String, Object> values = new LinkedHashMap<>();
    values.put(periodId, "2026-04-06/2026-04-07");
    values.put(daysId, "2");
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("requestTypeId", typeId);
    body.put("values", values);
    HttpResponse<String> res =
        client.post("/api/v1/companies/" + companyId + "/requests", write(body));
    assertThat(res.statusCode()).as(res.body()).isEqualTo(201);
    return read(res);
  }

  /** Submits a request with empty field values. */
  public JsonNode submitTextRequest(ApiClient client, String companyId, String typeId) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("requestTypeId", typeId);
    body.put("values", Map.of());
    HttpResponse<String> res =
        client.post("/api/v1/companies/" + companyId + "/requests", write(body));
    assertThat(res.statusCode()).as(res.body()).isEqualTo(201);
    return read(res);
  }

  /** Parses an HTTP response body into JSON. */
  public JsonNode read(HttpResponse<String> response) {
    return json.readTree(response.body());
  }

  /** Serializes a payload to JSON. */
  public String write(Object body) {
    return json.writeValueAsString(body);
  }

  /** Test employee identity with account ID and e-mail. */
  public record Person(String id, String accountId, String email) {}
}
