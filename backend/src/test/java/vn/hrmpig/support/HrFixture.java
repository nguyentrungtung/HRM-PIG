package vn.hrmpig.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.crypto.password.PasswordEncoder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.identity.internal.entity.Account;
import vn.hrmpig.identity.internal.entity.AccountStatus;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.organization.OrganizationFacade;

/**
 * Companies, units, accounts with roles and employee records over real HTTP, for integration tests
 * of HR features (TASK-021). Close it after each test to log the clients out.
 */
public final class HrFixture implements AutoCloseable {

  private static final String PASSWORD = "hr-fixture-password"; // test-only, kit:allow-secret

  private final int port;
  private final AccountRepository accounts;
  private final PasswordEncoder passwordEncoder;
  private final JsonMapper json;
  private final OrganizationFacade organization;
  private final List<ApiClient> clients = new ArrayList<>();
  private final ApiClient admin;

  /** Logs a new system administrator in. */
  public HrFixture(
      int port,
      AccountRepository accounts,
      PasswordEncoder passwordEncoder,
      JsonMapper json,
      OrganizationFacade organization) {
    this.port = port;
    this.accounts = accounts;
    this.passwordEncoder = passwordEncoder;
    this.json = json;
    this.organization = organization;
    this.admin = login(newAccount(true));
  }

  /** The system administrator. */
  public ApiClient admin() {
    return admin;
  }

  /** A new company; its code is also its employee-code prefix. */
  public String newCompany(String code) {
    HttpResponse<String> created =
        admin.post(
            "/api/v1/companies",
            "{\"code\":\"%s\",\"name\":\"Công ty %s\",\"employeeCodePrefix\":\"%s\"}"
                .formatted(code, code, code));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    return read(created).get("id").asString();
  }

  /** A new top-level unit with {@code code}. */
  public String newUnit(String companyId, String code, String name) {
    HttpResponse<String> created =
        admin.post(
            "/api/v1/companies/" + companyId + "/units",
            "{\"code\":\"%s\",\"name\":\"%s\",\"type\":\"DEPARTMENT\",\"parentId\":null}"
                .formatted(code, name));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    return read(created).get("id").asString();
  }

  /** A logged-in account holding the built-in role {@code role} of {@code companyId}. */
  public ApiClient userWithRole(String companyId, String role) {
    return login(accountWithRole(companyId, role));
  }

  /** E-mail of a new account holding the built-in role {@code role} of {@code companyId}. */
  public String accountWithRole(String companyId, String role) {
    String email = newAccount(false);
    owner()
        .update(
            "insert into iam_role_assignment (id, group_id, company_id, account_id, role_id,"
                + " unit_id, created_at, updated_at, version) select ?::uuid, ?, ?::uuid, a.id,"
                + " ?::uuid, null, now(), now(), 0 from iam_account a where a.email = ?",
            UUID.randomUUID().toString(),
            organization.groupId(),
            companyId,
            roleId(companyId, role),
            email);
    return email;
  }

  /** A new account without any role, with {@code email} (links to the record of that e-mail). */
  public String accountWithEmail(String email) {
    accounts.save(new Account(email, passwordEncoder.encode(PASSWORD), AccountStatus.ACTIVE));
    return email;
  }

  /** A logged-in client of an existing account. */
  public ApiClient login(String email) {
    ApiClient client = new ApiClient(port).login(email, PASSWORD);
    clients.add(client);
    return client;
  }

  /** Creates a working employee as the administrator; returns its id. */
  public String newEmployee(String companyId, String unitId) {
    HttpResponse<String> created =
        admin.post("/api/v1/employees", write(profile(companyId, unitId, nationalId(), email())));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    return read(created).get("id").asString();
  }

  /** Reads the generated employee code of an employee created in this fixture. */
  public String employeeCode(String employeeId) {
    HttpResponse<String> res = admin.get("/api/v1/employees/" + employeeId);
    assertThat(res.statusCode()).as(res.body()).isEqualTo(200);
    return read(res).get("code").asString();
  }

  /** Creates a custom role in {@code companyId}, assigns a fresh account to it, and logs in. */
  public ApiClient userWithCustomRole(
      String companyId,
      String scope,
      String unitId,
      boolean viewSensitive,
      List<Map<String, String>> permissions) {
    HttpResponse<String> roleRes =
        admin.post(
            "/api/v1/companies/" + companyId + "/roles",
            write(
                Map.of(
                    "name",
                    "Custom " + suffix(),
                    "scope",
                    scope,
                    "viewSensitive",
                    viewSensitive,
                    "permissions",
                    permissions)));
    assertThat(roleRes.statusCode()).as(roleRes.body()).isEqualTo(201);
    String roleId = read(roleRes).get("id").asString();
    String email = accountWithEmail("custom-" + suffix().toLowerCase() + "@test.vn");
    String accId =
        owner()
            .queryForObject(
                "select id::text from iam_account where email = ?", String.class, email);
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("roleId", roleId);
    if (unitId != null) {
      body.put("unitId", unitId);
    }
    HttpResponse<String> assign =
        admin.put("/api/v1/accounts/" + accId + "/companies/" + companyId + "/role", write(body));
    assertThat(assign.statusCode()).as(assign.body()).isIn(200, 201, 204);
    return login(email);
  }

  /** A valid create body with the required fields only. */
  public static Map<String, Object> profile(
      String companyId, String unitId, String nationalId, String email) {
    Map<String, Object> p = new LinkedHashMap<>();
    p.put("companyId", companyId);
    p.put("unitId", unitId);
    p.put("fullName", "Nguyễn Văn An");
    p.put("dateOfBirth", "1990-05-01");
    p.put("gender", "MALE");
    p.put("nationalId", nationalId);
    p.put("phone", "0912345678");
    p.put("email", email);
    p.put("hireDate", "2024-01-02");
    p.put("jobTitle", "Nhân viên");
    return p;
  }

  /** A random 12-digit national id. */
  public static String nationalId() {
    long digits = Math.floorMod(UUID.randomUUID().getLeastSignificantBits(), 1_000_000_000_000L);
    return String.format("%012d", digits);
  }

  /** A random e-mail. */
  public static String email() {
    return "emp-" + suffix().toLowerCase() + "@example.com";
  }

  /** Eight random upper-case characters. */
  public static String suffix() {
    return UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
  }

  /** JDBC as the table owner (bypasses RLS) for setup and checks. */
  public static JdbcTemplate owner() {
    return new JdbcTemplate(
        new DriverManagerDataSource(
            IntegrationTestSupport.POSTGRES.getJdbcUrl(),
            IntegrationTestSupport.POSTGRES.getUsername(),
            IntegrationTestSupport.POSTGRES.getPassword()));
  }

  /** The JSON body of a response. */
  public JsonNode read(HttpResponse<String> response) {
    return json.readTree(response.body());
  }

  /** A value as JSON. */
  public String write(Object value) {
    return json.writeValueAsString(value);
  }

  @Override
  public void close() {
    clients.forEach(ApiClient::close);
  }

  private String newAccount(boolean systemAdmin) {
    String email = "hr-user-" + UUID.randomUUID() + "@example.com";
    Account account = new Account(email, passwordEncoder.encode(PASSWORD), AccountStatus.ACTIVE);
    if (systemAdmin) {
      account.grantSystemAdmin();
    }
    accounts.save(account);
    return email;
  }

  private String roleId(String companyId, String name) {
    for (JsonNode role : read(admin.get("/api/v1/companies/" + companyId + "/roles"))) {
      if (role.get("name").asString().equals(name)) {
        return role.get("id").asString();
      }
    }
    throw new AssertionError("no role " + name);
  }
}
