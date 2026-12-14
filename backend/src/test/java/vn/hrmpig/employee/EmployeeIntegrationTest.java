package vn.hrmpig.employee;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.identity.internal.entity.Account;
import vn.hrmpig.identity.internal.entity.AccountStatus;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.support.ApiClient;
import vn.hrmpig.support.IntegrationTestSupport;

/** US-02, US-05 (TASK-017): employee records over real HTTP, PostgreSQL (RLS) and Redis. */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
class EmployeeIntegrationTest extends IntegrationTestSupport {

  private static final String PASSWORD =
      "employee-test-password"; // test-only fixture, kit:allow-secret
  private static final String EMPLOYEES = "/api/v1/employees";
  private static final String BANK_ACCOUNT = "0123456789012";

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JsonMapper json;
  @Autowired private OrganizationFacade organization;
  @MockitoBean private JavaMailSender mail;

  private final List<ApiClient> clients = new ArrayList<>();
  private ApiClient admin;
  private String company;
  private String prefix;
  private String sales;
  private String salesNorth;
  private String accounting;

  @BeforeEach
  void companyWithUnits() {
    admin = login(newAccount(true));
    prefix = "P" + suffix().substring(0, 5);
    company = newCompany(prefix);
    sales = newUnit(company, "Kinh doanh", null);
    salesNorth = newUnit(company, "KD Miền Bắc", sales);
    accounting = newUnit(company, "Kế toán", null);
  }

  @AfterEach
  void logout() {
    clients.forEach(ApiClient::close);
  }

  @Test
  void createdEmployeeGetsTheNextCodeOfItsCompany() {
    ApiClient hr = userWithRole("HR", null);

    HttpResponse<String> first = hr.post(EMPLOYEES, body(profile(sales, nationalId(), email())));
    HttpResponse<String> second = hr.post(EMPLOYEES, body(profile(sales, nationalId(), email())));

    assertThat(first.statusCode()).isEqualTo(201);
    assertThat(read(first).get("code").asString()).isEqualTo(prefix + "00001");
    assertThat(read(second).get("code").asString()).isEqualTo(prefix + "00002");
    JsonNode shown = read(hr.get(EMPLOYEES + "/" + read(first).get("id").asString()));
    assertThat(shown.get("fullName").asString()).isEqualTo("Nguyễn Văn An");
    assertThat(shown.get("unitId").asString()).isEqualTo(sales);
    assertThat(shown.get("companyId").asString()).isEqualTo(company);
    assertThat(shown.get("jobTitle").asString()).isEqualTo("Nhân viên kinh doanh");
    assertThat(shown.get("status").asString()).isEqualTo("ACTIVE");
    assertThat(shown.get("dependents").get(0).get("fullName").asString()).isEqualTo("Nguyễn Bé");
    assertThat(shown.get("education").get(0).get("school").asString()).isEqualTo("ĐH Bách khoa");
    assertThat(auditCount(read(first).get("id").asString(), "CREATE")).isEqualTo(1);
  }

  @Test
  void invalidProfilesAreRejected() {
    ApiClient hr = userWithRole("HR", null);
    final String otherUnit = newUnit(newCompany("Q" + suffix().substring(0, 5)), "Khác", null);

    assertFieldError(hr, with("fullName", " "), "fullName");
    assertFieldError(hr, with("nationalId", "00109000000"), "nationalId");
    assertFieldError(hr, with("phone", "091234567"), "phone");
    assertFieldError(hr, with("dateOfBirth", "2030-01-01"), "bornBeforeHire");
    HttpResponse<String> wrongUnit = hr.post(EMPLOYEES, body(with("unitId", otherUnit)));
    assertThat(wrongUnit.statusCode()).isEqualTo(422);
    assertThat(wrongUnit.body()).contains("EMPLOYEE_INVALID_UNIT");
    assertThat(employeesOf(company)).isZero();
  }

  @Test
  void duplicateNationalIdOfActiveEmployeeIsRejected() {
    String nationalId = nationalId();
    assertThat(admin.post(EMPLOYEES, body(profile(sales, nationalId, email()))).statusCode())
        .isEqualTo(201);
    String other = newCompany("R" + suffix().substring(0, 5));
    final String otherUnit = newUnit(other, "Phòng", null);
    ApiClient otherHr = userWithRole(other, "HR", null);

    Map<String, Object> copy = profile(otherUnit, nationalId, email());
    copy.put("companyId", other);
    HttpResponse<String> duplicate = otherHr.post(EMPLOYEES, body(copy));

    assertThat(duplicate.statusCode()).isEqualTo(409);
    assertThat(duplicate.body()).contains("EMPLOYEE_NATIONAL_ID_EXISTS");
    assertThat(employeesOf(other)).isZero();
  }

  @Test
  void managerWithoutSensitiveRightSeesMaskedValues() {
    String id = created(admin, profile(sales, nationalIdEnding0001(), email()));
    ApiClient manager = userWithRole("Quản lý", sales);

    JsonNode shown = read(manager.get(EMPLOYEES + "/" + id));

    assertThat(shown.get("nationalId").asString()).isEqualTo("********0001");
    assertThat(shown.get("bankAccount").asString()).isEqualTo("*********9012");
    assertThat(shown.get("sensitiveMasked").asBoolean()).isTrue();
    assertThat(auditCount(id, "VIEW_SENSITIVE")).isZero();
  }

  @Test
  void sensitiveViewIsLogged() {
    String id = created(admin, profile(sales, nationalIdEnding0001(), email()));
    String hrEmail = newAccount(false);
    assign(hrEmail, company, roleId(company, "HR"), null);
    ApiClient hr = login(hrEmail);

    JsonNode shown = read(hr.get(EMPLOYEES + "/" + id));

    assertThat(shown.get("nationalId").asString()).endsWith("0001").doesNotContain("*");
    assertThat(shown.get("bankAccount").asString()).isEqualTo(BANK_ACCOUNT);
    Map<String, Object> entry =
        owner()
            .queryForMap(
                "select actor_email, array_to_string(fields, ',') as fields, occurred_at"
                    + " from audit_log where entity_id = ?::uuid and action = 'VIEW_SENSITIVE'",
                id);
    assertThat(entry.get("actor_email")).isEqualTo(hrEmail);
    assertThat(entry.get("fields").toString().split(","))
        .contains("NATIONAL_ID", "BANK_ACCOUNT", "TAX_CODE", "DEPENDENT_TAX_CODE");
    assertThat(entry.get("occurred_at")).isNotNull();
  }

  @Test
  void employeeSeesOwnProfile() {
    String email = newAccount(false);
    assign(email, company, roleId(company, "Nhân viên"), null);
    String id = created(admin, profile(sales, nationalIdEnding0001(), email.toUpperCase()));
    ApiClient self = login(email);

    HttpResponse<String> mine = self.get(EMPLOYEES + "/me");

    assertThat(mine.statusCode()).isEqualTo(200);
    assertThat(read(mine).get("id").asString()).isEqualTo(id);
    assertThat(read(mine).get("nationalId").asString()).doesNotContain("*");
    assertThat(auditCount(id, "VIEW_SENSITIVE")).isEqualTo(1);
    HttpResponse<String> unlinked = admin.get(EMPLOYEES + "/me");
    assertThat(unlinked.statusCode()).isEqualTo(404);
    assertThat(unlinked.body()).contains("EMPLOYEE_PROFILE_NOT_LINKED");
  }

  @Test
  void employeeCannotOpenSomeoneElsesProfile() {
    String email = newAccount(false);
    assign(email, company, roleId(company, "Nhân viên"), null);
    created(admin, profile(sales, nationalId(), email));
    Map<String, Object> colleague = profile(sales, nationalId(), email());
    String other = created(admin, colleague);
    ApiClient self = login(email);

    assertThat(self.get(EMPLOYEES + "/" + other).statusCode()).isEqualTo(403);
    colleague.put("version", 0);
    assertThat(self.put(EMPLOYEES + "/" + other, body(colleague)).statusCode()).isEqualTo(403);
    assertThat(self.post(EMPLOYEES, body(profile(sales, nationalId(), email()))).statusCode())
        .isEqualTo(403);
  }

  @Test
  void listFollowsTheDataScope() {
    final String inSales = created(admin, profile(sales, nationalId(), email()));
    final String inNorth = created(admin, profile(salesNorth, nationalId(), email()));
    created(admin, profile(accounting, nationalId(), email()));
    String other = newCompany("S" + suffix().substring(0, 5));
    Map<String, Object> elsewhere = profile(newUnit(other, "Phòng", null), nationalId(), email());
    elsewhere.put("companyId", other);
    created(admin, elsewhere);
    ApiClient manager = userWithRole("Quản lý", sales);

    JsonNode page = read(manager.get(EMPLOYEES + "?size=100"));

    Set<String> ids = new HashSet<>();
    page.get("content").forEach(e -> ids.add(e.get("id").asString()));
    assertThat(ids).containsExactlyInAnyOrder(inSales, inNorth);
    assertThat(page.get("totalElements").asLong()).isEqualTo(2);
    assertThat(page.get("content").get(0).has("nationalId")).isFalse();
    JsonNode north = read(manager.get(EMPLOYEES + "?unitId=" + salesNorth));
    assertThat(north.get("totalElements").asLong()).isEqualTo(1);
    assertThat(read(admin.get(EMPLOYEES + "?companyId=" + company)).get("totalElements").asLong())
        .isEqualTo(3);
  }

  @Test
  void profileLinksExistingAccount() {
    String email = newAccount(false);

    String id = created(admin, profile(sales, nationalId(), email.toUpperCase()));

    assertThat(read(admin.get(EMPLOYEES + "/" + id)).get("accountId").asString())
        .isEqualTo(accountId(email));
  }

  @Test
  void newAccountLinksExistingProfile() {
    String email = "new-" + suffix().toLowerCase() + "@example.com";
    String id = created(admin, profile(sales, nationalId(), email));
    assertThat(read(admin.get(EMPLOYEES + "/" + id)).get("accountId").isNull()).isTrue();

    HttpResponse<String> account =
        admin.post(
            "/api/v1/companies/" + company + "/accounts",
            "{\"email\":\"%s\",\"roleId\":\"%s\"}".formatted(email, roleId(company, "Nhân viên")));

    assertThat(account.statusCode()).isEqualTo(201);
    String accountId = read(account).get("id").asString();
    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(() ->
            assertThat(read(admin.get(EMPLOYEES + "/" + id)).get("accountId").asString())
                .isEqualTo(accountId));
  }

  @Test
  void updateIsLoggedWithChangedFieldsOnly() {
    ApiClient hr = userWithRole("HR", null);
    Map<String, Object> profile = profile(sales, nationalId(), email());
    String id = created(hr, profile);
    profile.put("phone", "0987654321");
    profile.put("bankAccount", "999888777");
    profile.put("version", read(hr.get(EMPLOYEES + "/" + id)).get("version").asLong());

    HttpResponse<String> updated = hr.put(EMPLOYEES + "/" + id, body(profile));
    HttpResponse<String> stale = hr.put(EMPLOYEES + "/" + id, body(profile));

    assertThat(updated.statusCode()).isEqualTo(200);
    String fields =
        owner()
            .queryForObject(
                "select array_to_string(fields, ',') from audit_log"
                    + " where entity_id = ?::uuid and action = 'UPDATE'",
                String.class,
                id);
    assertThat(fields.split(",")).containsExactlyInAnyOrder("PHONE", "BANK_ACCOUNT");
    assertThat(fields).doesNotContain("0987654321", "999888777");
    assertThat(stale.statusCode()).isEqualTo(409);
    assertThat(stale.body()).contains("COMMON_CONFLICT");
    assertThat(read(hr.get(EMPLOYEES + "/" + id)).get("phone").asString()).isEqualTo("0987654321");
  }

  @Test
  void sensitiveColumnsAreEncryptedAtRest() {
    String nationalId = nationalIdEnding0001();
    String id = created(admin, profile(sales, nationalId, email()));

    Map<String, Object> row =
        owner()
            .queryForMap(
                "select national_id, national_id_hash, bank_account, tax_code"
                    + " from emp_employee where id = ?::uuid",
                id);

    for (String column : List.of("national_id", "bank_account", "tax_code")) {
      assertThat(row.get(column)).isInstanceOf(byte[].class);
      String raw = new String((byte[]) row.get(column), StandardCharsets.ISO_8859_1);
      assertThat(raw).doesNotContain(nationalId, BANK_ACCOUNT, "0101234567");
    }
    // a hex digest may contain any 4 digits by chance: check the format and the whole value
    assertThat(row.get("national_id_hash").toString())
        .hasSize(64)
        .matches("[0-9a-f]{64}")
        .doesNotContain(nationalId);
  }

  @Test
  void ownProfileNeedsNoRoleInItsCompany() {
    String other = newCompany("S" + suffix().substring(0, 5));
    String email = newAccount(false);
    assign(email, other, roleId(other, "Nhân viên"), null);
    String id = created(admin, profile(sales, nationalId(), email));

    HttpResponse<String> mine = login(email).get(EMPLOYEES + "/me");

    assertThat(mine.statusCode()).as(mine.body()).isEqualTo(200);
    assertThat(read(mine).get("id").asString()).isEqualTo(id);
    assertThat(auditCount(id, "VIEW_SENSITIVE")).isEqualTo(1);
  }

  @Test
  void emptyOptionalValuesCountAsAbsent() {
    Map<String, Object> p = profile(sales, nationalId(), email());
    p.put("taxCode", "");
    p.put("socialInsuranceNo", "");
    p.put("bankAccount", "");
    p.put("emergencyContact", Map.of("name", "", "relation", "", "phone", ""));
    p.put(
        "dependents",
        List.of(
            Map.of(
                "fullName",
                "Nguyễn Bé",
                "relation",
                "Con",
                "dateOfBirth",
                "2020-01-01",
                "taxCode",
                "")));

    JsonNode shown = read(admin.get(EMPLOYEES + "/" + created(admin, p)));

    assertThat(shown.hasNonNull("taxCode")).isFalse();
    assertThat(shown.hasNonNull("bankAccount")).isFalse();
    assertFieldError(admin, with("taxCode", "12"), "taxCode");
  }

  @Test
  void groupRoleCarriesNoRightsToOtherCompanies() {
    String other = newCompany("G" + suffix().substring(0, 5));
    Map<String, Object> elsewhere = profile(newUnit(other, "Phòng", null), nationalId(), email());
    elsewhere.put("companyId", other);
    final String foreign = created(admin, elsewhere);
    final String own = created(admin, profile(sales, nationalId(), email()));
    String email = newAccount(false);
    assign(email, company, newRole(company, "GROUP", List.of("EMPLOYEES:VIEW")), null);
    ApiClient user = login(email);

    JsonNode page = read(user.get(EMPLOYEES + "?size=100"));

    Set<String> ids = new HashSet<>();
    page.get("content").forEach(e -> ids.add(e.get("id").asString()));
    assertThat(ids).contains(own).doesNotContain(foreign);
    assertThat(user.get(EMPLOYEES + "/" + foreign).statusCode()).isEqualTo(403);
  }

  @Test
  void maskedEditorCannotChangeTheRecord() {
    String id = created(admin, profile(sales, nationalId(), email()));
    String email = newAccount(false);
    assign(
        email,
        company,
        newRole(company, "COMPANY", List.of("EMPLOYEES:VIEW", "EMPLOYEES:UPDATE")),
        null);
    ApiClient editor = login(email);
    JsonNode shown = read(editor.get(EMPLOYEES + "/" + id));
    assertThat(shown.get("sensitiveMasked").asBoolean()).isTrue();
    Map<String, Object> hijack = profile(sales, nationalId(), email);
    hijack.put("version", shown.get("version").asLong());

    HttpResponse<String> response = editor.put(EMPLOYEES + "/" + id, body(hijack));

    assertThat(response.statusCode()).isEqualTo(403);
    assertThat(read(admin.get(EMPLOYEES + "/" + id)).get("accountId").isNull()).isTrue();
  }

  @Test
  void editKeepsTheExistingAccountLink() {
    String linked = newAccount(false);
    String id = created(admin, profile(sales, nationalId(), linked));
    Map<String, Object> changed = profile(sales, nationalId(), email());
    changed.put("version", read(admin.get(EMPLOYEES + "/" + id)).get("version").asLong());

    assertThat(admin.put(EMPLOYEES + "/" + id, body(changed)).statusCode()).isEqualTo(200);

    assertThat(read(admin.get(EMPLOYEES + "/" + id)).get("accountId").asString())
        .isEqualTo(accountId(linked));
  }

  // ------------------------------------------------- approver relations (TASK-026 AC9, AC10)

  @Test
  void setsUnitHead() {
    String head = created(admin, profile(sales, nationalId(), email()));

    HttpResponse<String> saved = admin.put("/api/v1/units/" + sales, unitBody(sales, head));

    assertThat(saved.statusCode()).as(saved.body()).isEqualTo(200);
    assertThat(read(saved).get("headEmployeeId").asString()).isEqualTo(head);
    assertThat(unitOf(company, sales).get("headEmployeeId").asString()).isEqualTo(head);
    assertThat(unitOf(company, sales).get("headName").asString()).isEqualTo("Nguyễn Văn An");
    HttpResponse<String> cleared = admin.put("/api/v1/units/" + sales, unitBody(sales, null));
    assertThat(read(cleared).get("headEmployeeId").isNull()).isTrue();
  }

  @Test
  void refusesInvalidUnitHead() {
    String other = newCompany("Q" + suffix().substring(0, 5));
    String stranger = created(admin, otherCompanyProfile(other));
    String leaver = created(admin, profile(sales, nationalId(), email()));
    terminate(leaver);

    for (String head : List.of(stranger, leaver, UUID.randomUUID().toString())) {
      HttpResponse<String> refused = admin.put("/api/v1/units/" + sales, unitBody(sales, head));
      assertThat(refused.statusCode()).as(refused.body()).isEqualTo(422);
      assertThat(refused.body()).contains("ORG_UNIT_INVALID_HEAD");
    }
    assertThat(unitOf(company, sales).get("headEmployeeId").isNull()).isTrue();
  }

  @Test
  void setsDirectManager() {
    String manager = created(admin, profile(accounting, nationalId(), email()));
    String id = created(admin, profile(sales, nationalId(), email()));

    HttpResponse<String> saved = admin.post(transfers(id), body(managedBy(manager)));

    assertThat(saved.statusCode()).as(saved.body()).isEqualTo(201);
    JsonNode shown = read(admin.get(EMPLOYEES + "/" + id));
    assertThat(shown.get("managerId").asString()).isEqualTo(manager);
    assertThat(shown.get("managerName").asString()).isEqualTo("Nguyễn Văn An");
  }

  @Test
  void refusesInvalidManager() {
    String other = newCompany("Q" + suffix().substring(0, 5));
    String stranger = created(admin, otherCompanyProfile(other));
    String leaver = created(admin, profile(sales, nationalId(), email()));
    terminate(leaver);
    String id = created(admin, profile(sales, nationalId(), email()));

    for (String manager : List.of(id, stranger, leaver)) {
      HttpResponse<String> refused = admin.post(transfers(id), body(managedBy(manager)));
      assertThat(refused.statusCode()).as(refused.body()).isEqualTo(422);
      assertThat(refused.body()).contains("EMPLOYEE_INVALID_MANAGER");
    }
    assertThat(read(admin.get(EMPLOYEES + "/" + id)).get("managerId").isNull()).isTrue();
  }

  /** The manager changes through a transfer (TASK-018): same unit and title, effective today. */
  private Map<String, Object> managedBy(String managerId) {
    Map<String, Object> transfer = new LinkedHashMap<>();
    transfer.put("effectiveDate", LocalDate.now().toString());
    transfer.put("unitId", sales);
    transfer.put("jobTitle", "Nhân viên");
    transfer.put("managerId", managerId);
    return transfer;
  }

  private static String transfers(String id) {
    return EMPLOYEES + "/" + id + "/transfers";
  }

  private Map<String, Object> otherCompanyProfile(String otherCompany) {
    Map<String, Object> p = profile(newUnit(otherCompany, "Khác", null), nationalId(), email());
    p.put("companyId", otherCompany);
    return p;
  }

  private String unitBody(String unitId, String headEmployeeId) {
    JsonNode unit = unitOf(company, unitId);
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("code", unit.get("code").asString());
    body.put("name", unit.get("name").asString());
    body.put("type", unit.get("type").asString());
    body.put("headEmployeeId", headEmployeeId);
    body.put("version", unit.get("version").asLong());
    return json.writeValueAsString(body);
  }

  private JsonNode unitOf(String companyId, String unitId) {
    for (JsonNode unit : read(admin.get("/api/v1/companies/" + companyId + "/units"))) {
      if (unit.get("id").asString().equals(unitId)) {
        return unit;
      }
    }
    throw new AssertionError("no unit " + unitId);
  }

  private static void terminate(String employeeId) {
    owner().update("update emp_employee set status = 'TERMINATED' where id = ?::uuid", employeeId);
  }

  // ---------------------------------------------------------------- fixtures

  private String newRole(String companyId, String scope, List<String> permissions) {
    StringBuilder items = new StringBuilder();
    for (String permission : permissions) {
      String[] parts = permission.split(":");
      items.append(items.isEmpty() ? "" : ",");
      items.append("{\"feature\":\"%s\",\"action\":\"%s\"}".formatted(parts[0], parts[1]));
    }
    HttpResponse<String> created =
        admin.post(
            "/api/v1/companies/" + companyId + "/roles",
            "{\"name\":\"R %s\",\"scope\":\"%s\",\"viewSensitive\":false,\"permissions\":[%s]}"
                .formatted(suffix(), scope, items));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    return read(created).get("id").asString();
  }

  /** A unique national id ending in 0001 (TC-04: the mask shows the last four digits). */
  private static String nationalIdEnding0001() {
    return "0"
        + String.format("%07d", Math.floorMod(UUID.randomUUID().hashCode(), 10_000_000))
        + "0001";
  }

  private static String nationalId() {
    long digits = Math.floorMod(UUID.randomUUID().getLeastSignificantBits(), 1_000_000_000_000L);
    return String.format("%012d", digits);
  }

  private static String email() {
    return "emp-" + suffix().toLowerCase() + "@example.com";
  }

  private Map<String, Object> profile(String unitId, String nationalId, String email) {
    Map<String, Object> p = new LinkedHashMap<>();
    p.put("companyId", company);
    p.put("unitId", unitId);
    p.put("fullName", "Nguyễn Văn An");
    p.put("dateOfBirth", "1990-05-01");
    p.put("gender", "MALE");
    p.put("nationalId", nationalId);
    p.put("phone", "0912345678");
    p.put("email", email);
    p.put("hireDate", "2024-01-02");
    p.put("jobTitle", "Nhân viên kinh doanh");
    p.put("address", "Hà Nội");
    p.put("taxCode", "0101234567");
    p.put("socialInsuranceNo", "0123456789");
    p.put("bankAccount", BANK_ACCOUNT);
    p.put("bankName", "Vietcombank");
    p.put(
        "emergencyContact",
        Map.of("name", "Trần Thị Bình", "relation", "Vợ", "phone", "0911111111"));
    p.put(
        "dependents",
        List.of(
            Map.of(
                "fullName",
                "Nguyễn Bé",
                "relation",
                "Con",
                "dateOfBirth",
                "2020-01-01",
                "taxCode",
                "8000000001")));
    p.put(
        "education",
        List.of(
            Map.of(
                "level",
                "Đại học",
                "school",
                "ĐH Bách khoa",
                "major",
                "CNTT",
                "graduationYear",
                2012)));
    return p;
  }

  private Map<String, Object> with(String field, Object value) {
    Map<String, Object> p = profile(sales, nationalId(), email());
    p.put(field, value);
    return p;
  }

  private void assertFieldError(ApiClient client, Map<String, Object> profile, String field) {
    HttpResponse<String> response = client.post(EMPLOYEES, body(profile));
    assertThat(response.statusCode()).isEqualTo(400);
    List<String> fields = new ArrayList<>();
    read(response).get("errors").forEach(e -> fields.add(e.get("field").asString()));
    assertThat(fields).contains(field);
  }

  private String created(ApiClient client, Map<String, Object> profile) {
    HttpResponse<String> response = client.post(EMPLOYEES, body(profile));
    assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
    return read(response).get("id").asString();
  }

  private String body(Map<String, Object> profile) {
    return json.writeValueAsString(profile);
  }

  private JsonNode read(HttpResponse<String> response) {
    return json.readTree(response.body());
  }

  private ApiClient userWithRole(String role, String unitId) {
    return userWithRole(company, role, unitId);
  }

  private ApiClient userWithRole(String companyId, String role, String unitId) {
    String email = newAccount(false);
    assign(email, companyId, roleId(companyId, role), unitId);
    return login(email);
  }

  private ApiClient login(String email) {
    ApiClient client = new ApiClient(port).login(email, PASSWORD);
    clients.add(client);
    return client;
  }

  private String newAccount(boolean systemAdmin) {
    String email = "emp-user-" + UUID.randomUUID() + "@example.com";
    Account account = new Account(email, passwordEncoder.encode(PASSWORD), AccountStatus.ACTIVE);
    if (systemAdmin) {
      account.grantSystemAdmin();
    }
    accounts.save(account);
    return email;
  }

  private void assign(String email, String companyId, String roleId, String unitId) {
    owner()
        .update(
            "insert into iam_role_assignment (id, group_id, company_id, account_id, role_id,"
                + " unit_id, created_at, updated_at, version) select ?::uuid, ?, ?::uuid, a.id,"
                + " ?::uuid, ?::uuid, now(), now(), 0 from iam_account a where a.email = ?",
            UUID.randomUUID().toString(),
            organization.groupId(),
            companyId,
            roleId,
            unitId,
            email);
  }

  private String newCompany(String code) {
    HttpResponse<String> created =
        admin.post(
            "/api/v1/companies",
            "{\"code\":\"%s\",\"name\":\"Công ty %s\",\"employeeCodePrefix\":\"%s\"}"
                .formatted(code, code, code));
    assertThat(created.statusCode()).isEqualTo(201);
    return read(created).get("id").asString();
  }

  private String newUnit(String companyId, String name, String parentId) {
    String parent = parentId == null ? "null" : "\"" + parentId + "\"";
    HttpResponse<String> created =
        admin.post(
            "/api/v1/companies/" + companyId + "/units",
            "{\"code\":\"%s\",\"name\":\"%s\",\"type\":\"DEPARTMENT\",\"parentId\":%s}"
                .formatted(suffix(), name, parent));
    assertThat(created.statusCode()).isEqualTo(201);
    return read(created).get("id").asString();
  }

  private String roleId(String companyId, String name) {
    for (JsonNode role : read(admin.get("/api/v1/companies/" + companyId + "/roles"))) {
      if (role.get("name").asString().equals(name)) {
        return role.get("id").asString();
      }
    }
    throw new AssertionError("no role " + name);
  }

  private static String accountId(String email) {
    return owner()
        .queryForObject("select id::text from iam_account where email = ?", String.class, email);
  }

  private static long auditCount(String entityId, String action) {
    return owner()
        .queryForObject(
            "select count(*) from audit_log where entity_id = ?::uuid and action = ?",
            Long.class,
            entityId,
            action);
  }

  private static long employeesOf(String companyId) {
    return owner()
        .queryForObject(
            "select count(*) from emp_employee where company_id = ?::uuid", Long.class, companyId);
  }

  private static String suffix() {
    return UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
  }

  private static JdbcTemplate owner() {
    return new JdbcTemplate(
        new DriverManagerDataSource(
            POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
  }
}
