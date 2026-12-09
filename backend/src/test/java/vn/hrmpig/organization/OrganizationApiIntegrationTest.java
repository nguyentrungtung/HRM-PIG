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
import org.springframework.context.annotation.Bean;
import org.springframework.security.crypto.password.PasswordEncoder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.identity.internal.entity.Account;
import vn.hrmpig.identity.internal.entity.AccountStatus;
import vn.hrmpig.identity.internal.repository.AccountRepository;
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
  void nonAdminGets403() {
    String email = "plain-" + UUID.randomUUID() + "@example.com";
    accounts.save(new Account(email, passwordEncoder.encode(PASSWORD), AccountStatus.ACTIVE));
    try (ApiClient plain = new ApiClient(port).login(email, PASSWORD)) {
      HttpResponse<String> list = plain.get("/api/v1/companies");
      HttpResponse<String> create = plain.post("/api/v1/companies", company(code(), code()));

      assertThat(list.statusCode()).isEqualTo(403);
      assertThat(list.body()).contains("\"code\":\"COMMON_FORBIDDEN\"");
      assertThat(create.statusCode()).isEqualTo(403);
    }
  }

  private String newCompany() {
    String code = code();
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
