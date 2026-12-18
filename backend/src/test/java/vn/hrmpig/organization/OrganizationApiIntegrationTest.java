package vn.hrmpig.organization;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.crypto.password.PasswordEncoder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.identity.internal.entity.Account;
import vn.hrmpig.identity.internal.entity.AccountStatus;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.shared.cache.CacheNames;
import vn.hrmpig.shared.tenant.CurrentTenant;
import vn.hrmpig.shared.tenant.TenantContext;
import vn.hrmpig.support.ApiClient;
import vn.hrmpig.support.IntegrationTestSupport;

/** US-01 AC3–AC8 over real HTTP, PostgreSQL (RLS) and Redis. */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false"
    })
class OrganizationApiIntegrationTest extends IntegrationTestSupport {

  private static final String PASSWORD = "org-test-password"; // test-only fixture, kit:allow-secret
  private static final Set<UUID> UNITS_WITH_THREE_EMPLOYEES = ConcurrentHashMap.newKeySet();

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JsonMapper json;
  @Autowired private CacheManager cacheManager;
  @Autowired private OrganizationFacade organization;
  @Autowired private CurrentTenant currentTenant;

  private ApiClient admin;

  @BeforeEach
  void loginAsSystemAdmin() {
    String email = "org-admin-" + UUID.randomUUID() + "@example.com";
    Account account = new Account(email, passwordEncoder.encode(PASSWORD), AccountStatus.ACTIVE);
    account.grantSystemAdmin();
    accounts.save(account);
    admin = new ApiClient(port).login(email, PASSWORD);
  }

  @AfterEach
  void logout() {
    admin.close();
  }

  @Test
  void createsCompanyWithDefaults() {
    String code = code();
    HttpResponse<String> created = admin.post("/api/v1/companies", company(code, code));

    assertThat(created.statusCode()).isEqualTo(201);
    JsonNode body = json.readTree(created.body());
    assertThat(body.get("weeklyDaysOff").toString()).isEqualTo("[6,7]");
    assertThat(body.get("approvalReminderHours").asInt()).isEqualTo(24);
    assertThat(admin.get("/api/v1/companies").body()).contains("\"code\":\"" + code + "\"");
  }

  @Test
  void rejectsDuplicateCompanyCodeAndPrefix() {
    String code = code();
    admin.post("/api/v1/companies", company(code, code));

    HttpResponse<String> sameCode = admin.post("/api/v1/companies", company(code, code()));
    HttpResponse<String> samePrefix = admin.post("/api/v1/companies", company(code(), code));

    assertThat(sameCode.statusCode()).isEqualTo(409);
    assertThat(sameCode.body()).contains("\"code\":\"ORG_COMPANY_CODE_EXISTS\"");
    assertThat(samePrefix.statusCode()).isEqualTo(409);
    assertThat(samePrefix.body()).contains("\"code\":\"ORG_COMPANY_PREFIX_EXISTS\"");
  }

  @Test
  void addsDepartmentUnderBranch() {
    String company = newCompany();
    String hanoi = newUnit(company, "HN", "Hà Nội", "BRANCH", null);

    HttpResponse<String> created =
        admin.post(
            "/api/v1/companies/" + company + "/units", unit("KT", "Kế toán", "DEPARTMENT", hanoi));

    assertThat(created.statusCode()).isEqualTo(201);
    JsonNode list = json.readTree(admin.get("/api/v1/companies/" + company + "/units").body());
    assertThat(list)
        .anySatisfy(u -> {
          assertThat(u.get("name").asString()).isEqualTo("Kế toán");
          assertThat(u.get("parentId").asString()).isEqualTo(hanoi);
        });
  }

  @Test
  void rejectsDuplicateUnitCodeWithinCompany() {
    String company = newCompany();
    String other = newCompany();
    newUnit(company, "KT", "Kế toán", "DEPARTMENT", null);

    HttpResponse<String> duplicate =
        admin.post(
            "/api/v1/companies/" + company + "/units", unit("kt", "Kế toán 2", "DEPARTMENT", null));
    HttpResponse<String> otherCompany =
        admin.post(
            "/api/v1/companies/" + other + "/units", unit("KT", "Kế toán", "DEPARTMENT", null));

    assertThat(duplicate.statusCode()).isEqualTo(409);
    assertThat(duplicate.body())
        .contains("\"code\":\"ORG_UNIT_CODE_EXISTS\"")
        .contains("Mã đơn vị đã tồn tại");
    assertThat(otherCompany.statusCode()).isEqualTo(201);
  }

  @Test
  void refusesToDeleteUnitWithEmployeesOrChildren() {
    String company = newCompany();
    String hanoi = newUnit(company, "HN", "Hà Nội", "BRANCH", null);
    String accounting = newUnit(company, "KT", "Kế toán", "DEPARTMENT", hanoi);
    UNITS_WITH_THREE_EMPLOYEES.add(UUID.fromString(accounting));

    HttpResponse<String> withEmployees = admin.delete("/api/v1/units/" + accounting);
    final HttpResponse<String> withChildren = admin.delete("/api/v1/units/" + hanoi);
    UNITS_WITH_THREE_EMPLOYEES.remove(UUID.fromString(accounting));
    HttpResponse<String> empty = admin.delete("/api/v1/units/" + accounting);

    assertThat(withEmployees.statusCode()).isEqualTo(409);
    assertThat(withEmployees.body())
        .contains("\"code\":\"ORG_UNIT_HAS_EMPLOYEES\"")
        .contains("\"employeeCount\":3");
    assertThat(withChildren.statusCode()).isEqualTo(409);
    assertThat(withChildren.body()).contains("\"code\":\"ORG_UNIT_HAS_CHILDREN\"");
    assertThat(empty.statusCode()).isEqualTo(204);
  }

  @Test
  void movesSubtreeAndRejectsCycles() {
    String company = newCompany();
    String north = newUnit(company, "MB", "Miền Bắc", "BRANCH", null);
    String hanoi = newUnit(company, "HN", "Hà Nội", "BRANCH", null);
    String accounting = newUnit(company, "KT", "Kế toán", "DEPARTMENT", hanoi);

    HttpResponse<String> moved = admin.post("/api/v1/units/" + hanoi + "/move", parent(north));
    HttpResponse<String> cycle = admin.post("/api/v1/units/" + north + "/move", parent(accounting));
    HttpResponse<String> self = admin.post("/api/v1/units/" + hanoi + "/move", parent(hanoi));
    HttpResponse<String> toTop = admin.post("/api/v1/units/" + accounting + "/move", parent(null));

    assertThat(moved.statusCode()).isEqualTo(200);
    assertThat(json.readTree(moved.body()).get("parentId").asString()).isEqualTo(north);
    assertThat(cycle.statusCode()).isEqualTo(422);
    assertThat(cycle.body()).contains("\"code\":\"ORG_UNIT_INVALID_PARENT\"");
    assertThat(self.statusCode()).isEqualTo(422);
    assertThat(toTop.statusCode()).isEqualTo(200);
    // Kế toán is now top level, outside the Miền Bắc subtree: the same move is allowed
    HttpResponse<String> back = admin.post("/api/v1/units/" + north + "/move", parent(accounting));
    assertThat(back.statusCode()).isEqualTo(200);
  }

  @Test
  void movedSubtreeKeepsItsPathUnderTheNewParent() {
    String company = newCompany();
    String north = newUnit(company, "MB", "Miền Bắc", "BRANCH", null);
    String hanoi = newUnit(company, "HN", "Hà Nội", "BRANCH", null);
    String accounting = newUnit(company, "KT", "Kế toán", "DEPARTMENT", hanoi);

    admin.post("/api/v1/units/" + hanoi + "/move", parent(north));

    String path =
        owner()
            .queryForObject(
                "select unit_path from org_unit where id = ?::uuid", String.class, accounting);
    assertThat(path).isEqualTo("/" + north + "/" + hanoi + "/" + accounting + "/");
  }

  @Test
  void staleUnitFormIsRejected() {
    String company = newCompany();
    String unit = newUnit(company, "KT", "Kế toán", "DEPARTMENT", null);

    HttpResponse<String> first =
        admin.put("/api/v1/units/" + unit, unitUpdate("KT", "Kế toán A", "DEPARTMENT", 0));
    HttpResponse<String> stale =
        admin.put("/api/v1/units/" + unit, unitUpdate("KT", "Kế toán", "BRANCH", 0));

    assertThat(first.statusCode()).as(first.body()).isEqualTo(200);
    assertThat(stale.statusCode()).isEqualTo(409);
    assertThat(stale.body()).contains("\"code\":\"COMMON_CONFLICT\"");
    JsonNode list = json.readTree(admin.get("/api/v1/companies/" + company + "/units").body());
    assertThat(list)
        .singleElement()
        .satisfies(u -> {
          assertThat(u.get("name").asString()).isEqualTo("Kế toán A");
          assertThat(u.get("type").asString()).isEqualTo("DEPARTMENT");
        });
  }

  @Test
  void staleCompanyFormIsRejected() {
    String code = code();
    String id = newCompany(code);

    HttpResponse<String> first =
        admin.put("/api/v1/companies/" + id, companyUpdate(code, "Tên mới", code, 0));
    HttpResponse<String> stale =
        admin.put("/api/v1/companies/" + id, companyUpdate(code, "Tên cũ", code, 0));
    HttpResponse<String> current =
        admin.put("/api/v1/companies/" + id, companyUpdate(code, "Tên mới hơn", code, 1));

    assertThat(first.statusCode()).as(first.body()).isEqualTo(200);
    assertThat(stale.statusCode()).isEqualTo(409);
    assertThat(stale.body()).contains("\"code\":\"COMMON_CONFLICT\"");
    assertThat(current.statusCode()).isEqualTo(200);
    assertThat(json.readTree(current.body()).get("version").asLong()).isEqualTo(2);
  }

  @Test
  void updateWithoutVersionIsRejected() {
    String code = code();
    String company = newCompany(code);
    String unit = newUnit(company, "KT", "Kế toán", "DEPARTMENT", null);

    HttpResponse<String> unitResponse =
        admin.put("/api/v1/units/" + unit, unit("KT", "Kế toán", "DEPARTMENT", null));
    HttpResponse<String> companyResponse =
        admin.put("/api/v1/companies/" + company, company(code, code));

    assertThat(unitResponse.statusCode()).isEqualTo(400);
    assertThat(unitResponse.body()).contains("\"code\":\"COMMON_VALIDATION_FAILED\"");
    assertThat(companyResponse.statusCode()).isEqualTo(400);
  }

  @Test
  void concurrentCrossMovesNeverBuildCycles() {
    for (int round = 0; round < 5; round++) {
      String company = newCompany();
      String a = newUnit(company, "A", "Đơn vị A", "BRANCH", null);
      String b = newUnit(company, "B", "Đơn vị B", "BRANCH", null);

      CompletableFuture<HttpResponse<String>> firstUnderSecond =
          CompletableFuture.supplyAsync(
              () -> admin.post("/api/v1/units/" + a + "/move", parent(b)));
      CompletableFuture<HttpResponse<String>> secondUnderFirst =
          CompletableFuture.supplyAsync(
              () -> admin.post("/api/v1/units/" + b + "/move", parent(a)));

      List<Integer> statuses =
          List.of(firstUnderSecond.join().statusCode(), secondUnderFirst.join().statusCode());
      assertThat(statuses).containsExactlyInAnyOrder(200, 422);
      JsonNode units = json.readTree(admin.get("/api/v1/companies/" + company + "/units").body());
      assertThat(units).anySatisfy(u -> assertThat(u.get("parentId").isNull()).isTrue());
    }
  }

  @Test
  void nonAdminReadsOnlyTheirCompaniesAndCannotChangeThem() {
    String company = newCompany();
    String email = "plain-" + UUID.randomUUID() + "@example.com";
    accounts.save(new Account(email, passwordEncoder.encode(PASSWORD), AccountStatus.ACTIVE));
    try (ApiClient plain = new ApiClient(port).login(email, PASSWORD)) {
      HttpResponse<String> list = plain.get("/api/v1/companies");
      HttpResponse<String> units = plain.get("/api/v1/companies/" + company + "/units");
      HttpResponse<String> create = plain.post("/api/v1/companies", company(code(), code()));

      assertThat(list.statusCode()).isEqualTo(200);
      assertThat(list.body()).doesNotContain(company); // no role in any company: sees none
      assertThat(units.statusCode()).isEqualTo(404);
      assertThat(create.statusCode()).isEqualTo(403);
      assertThat(create.body()).contains("\"code\":\"COMMON_FORBIDDEN\"");
    }
  }

  @Test
  void cachesOrgTreeAndCompanySettingsWithEvictionAndTenantIsolation() {
    String code = code();
    String companyId = newCompany(code);
    UUID companyUuid = UUID.fromString(companyId);
    String unitId = newUnit(companyId, "KT", "Kế toán", "DEPARTMENT", null);

    // Warm org-unit-tree and company-settings caches via real HTTP & facade
    HttpResponse<String> unitsBefore = admin.get("/api/v1/companies/" + companyId + "/units");
    HttpResponse<String> companyBefore = admin.get("/api/v1/companies/" + companyId);
    assertThat(unitsBefore.statusCode()).isEqualTo(200);
    assertThat(companyBefore.statusCode()).isEqualTo(200);
    assertThat(cacheManager.getCache(CacheNames.ORG_UNIT_TREE).get(companyUuid)).isNotNull();
    assertThat(cacheManager.getCache(CacheNames.COMPANY_SETTINGS).get(companyUuid)).isNotNull();

    // Update unit and company -> caches evicted after commit, fresh data returned immediately
    assertThat(
            admin
                .put(
                    "/api/v1/units/" + unitId,
                    unitUpdate("KT", "Kế toán tổng hợp", "DEPARTMENT", 0))
                .statusCode())
        .isEqualTo(200);
    JsonNode unitsAfter =
        json.readTree(admin.get("/api/v1/companies/" + companyId + "/units").body());
    assertThat(unitsAfter)
        .singleElement()
        .satisfies(u -> assertThat(u.get("name").asString()).isEqualTo("Kế toán tổng hợp"));

    assertThat(
            admin
                .put(
                    "/api/v1/companies/" + companyId,
                    companyUpdate(code, "Công ty Đã Cập Nhật", code, 0))
                .statusCode())
        .isEqualTo(200);
    JsonNode companyAfter = json.readTree(admin.get("/api/v1/companies/" + companyId).body());
    assertThat(companyAfter.get("name").asString()).isEqualTo("Công ty Đã Cập Nhật");

    // Cross-company / unauthorized user must NEVER bypass RLS even when both caches are warm
    String outsiderEmail = "cache-outsider-" + UUID.randomUUID() + "@example.com";
    accounts.save(
        new Account(outsiderEmail, passwordEncoder.encode(PASSWORD), AccountStatus.ACTIVE));
    try (ApiClient outsider = new ApiClient(port).login(outsiderEmail, PASSWORD)) {
      assertThat(outsider.get("/api/v1/companies/" + companyId + "/units").statusCode())
          .isEqualTo(404);
      assertThat(outsider.get("/api/v1/companies/" + companyId).statusCode()).isEqualTo(404);
    }

    // Facade reads & updates evict company-settings cleanly under tenant context
    TenantContext wholeGroup = TenantContext.wholeGroup(organization.groupId());
    currentTenant.runAs(
        wholeGroup,
        () -> {
          assertThat(organization.units(companyUuid)).hasSize(1);
          assertThat(organization.unitIdsByCode(companyUuid)).containsKey("kt");
          organization.updateWeeklyDaysOff(companyUuid, List.of(7));
          assertThat(organization.weeklyDaysOff(companyUuid)).contains(List.of(7));
          organization.updateApprovalReminderHours(companyUuid, 12);
          assertThat(organization.approvalReminderHours(companyUuid)).contains(12);
        });
  }

  private String newCompany() {
    return newCompany(code());
  }

  private String newCompany(String code) {
    HttpResponse<String> created = admin.post("/api/v1/companies", company(code, code));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    return json.readTree(created.body()).get("id").asString();
  }

  private String newUnit(String company, String code, String name, String type, String parent) {
    HttpResponse<String> created =
        admin.post("/api/v1/companies/" + company + "/units", unit(code, name, type, parent));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    return json.readTree(created.body()).get("id").asString();
  }

  private static String company(String code, String prefix) {
    return "{\"code\":\"%s\",\"name\":\"Công ty %s\",\"employeeCodePrefix\":\"%s\"}"
        .formatted(code, code, prefix);
  }

  private static String unit(String code, String name, String type, String parentId) {
    return "{\"code\":\"%s\",\"name\":\"%s\",\"type\":\"%s\",\"parentId\":%s}"
        .formatted(code, name, type, parentId == null ? "null" : "\"" + parentId + "\"");
  }

  private static String unitUpdate(String code, String name, String type, long version) {
    return "{\"code\":\"%s\",\"name\":\"%s\",\"type\":\"%s\",\"version\":%d}"
        .formatted(code, name, type, version);
  }

  private static String companyUpdate(String code, String name, String prefix, long version) {
    return ("{\"code\":\"%s\",\"name\":\"%s\",\"employeeCodePrefix\":\"%s\"," + "\"version\":%d}")
        .formatted(code, name, prefix, version);
  }

  private static JdbcTemplate owner() {
    return new JdbcTemplate(
        new DriverManagerDataSource(
            POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
  }

  private static String parent(String parentId) {
    return "{\"parentId\":%s}".formatted(parentId == null ? "null" : "\"" + parentId + "\"");
  }

  private static String code() {
    return TenantIsolationIntegrationTest.code();
  }

  /** Stands in for the employee module (TASK-017): 3 employees in marked units. */
  @TestConfiguration
  static class ThreeEmployees {
    @Bean
    UnitMembershipCounter threeEmployees() {
      return unitId -> UNITS_WITH_THREE_EMPLOYEES.contains(unitId) ? 3 : 0;
    }
  }
}
