package vn.hrmpig.identity;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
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
import vn.hrmpig.shared.cache.CacheNames;
import vn.hrmpig.support.ApiClient;
import vn.hrmpig.support.IntegrationTestSupport;

/**
 * SEC-05, SEC-06, SEC-11 (TASK-045 TC-02): backend security headers, no-store on sensitive PII
 * responses, rejection of untrusted CORS origins, and non-PII cache boundary.
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
class SecurityHeadersIntegrationTest extends IntegrationTestSupport {

  private static final String PASSWORD = "sec-headers-password-123"; // kit:allow-secret
  private static final AtomicLong SEQ = new AtomicLong(970_000_000_000L);

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JsonMapper json;
  @Autowired private OrganizationFacade organization;
  @MockitoBean private JavaMailSender mail;

  private final List<ApiClient> clients = new ArrayList<>();
  private ApiClient admin;
  private JdbcTemplate owner;

  @BeforeEach
  void setUp() {
    owner =
        new JdbcTemplate(
            new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
    admin = login(createAdminAccount());
  }

  @AfterEach
  void tearDown() {
    clients.forEach(ApiClient::close);
    clients.clear();
  }

  @Test
  void enforcesSecurityHeadersNoStoreAndRejectsUntrustedOrigin() throws Exception {
    UUID companyId = createCompany();
    UUID unitId = createUnit(companyId);
    UUID employeeId = createEmployeeWithSensitiveFields(companyId, unitId);

    // 1. Sensitive employee record endpoint sets nosniff, X-Frame-Options: DENY, Cache-Control:
    // no-store
    HttpResponse<String> sensitiveRes = admin.get("/api/v1/employees/" + employeeId);
    assertThat(sensitiveRes.statusCode()).isEqualTo(200);
    JsonNode empJson = json.readTree(sensitiveRes.body());
    assertThat(empJson.get("sensitiveMasked").asBoolean()).isFalse();
    assertSecurityHeaders(sensitiveRes);

    // 2. Authenticated session endpoint also carries nosniff, DENY, no-store
    HttpResponse<String> meRes = admin.get("/api/v1/auth/me");
    assertThat(meRes.statusCode()).isEqualTo(200);
    assertSecurityHeaders(meRes);

    // 3. Untrusted Origin never receives wildcard or echoed Access-Control-Allow-Origin
    try (HttpClient rawHttp = HttpClient.newHttpClient()) {
      HttpRequest evilGet =
          HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/health"))
              .header("Origin", "https://evil.example")
              .GET()
              .build();
      HttpResponse<String> evilGetRes = rawHttp.send(evilGet, HttpResponse.BodyHandlers.ofString());
      assertThat(evilGetRes.statusCode()).isEqualTo(200);
      assertThat(evilGetRes.headers().firstValue("X-Content-Type-Options")).contains("nosniff");
      assertThat(evilGetRes.headers().firstValue("X-Frame-Options")).contains("DENY");
      assertThat(evilGetRes.headers().allValues("Access-Control-Allow-Origin")).isEmpty();

      HttpRequest evilPreflight =
          HttpRequest.newBuilder(
                  URI.create("http://localhost:" + port + "/api/v1/employees/" + employeeId))
              .header("Origin", "https://evil.example")
              .header("Access-Control-Request-Method", "GET")
              .method("OPTIONS", HttpRequest.BodyPublishers.noBody())
              .build();
      HttpResponse<String> preflightRes =
          rawHttp.send(evilPreflight, HttpResponse.BodyHandlers.ofString());
      assertThat(preflightRes.headers().allValues("Access-Control-Allow-Origin")).isEmpty();
    }

    // 4. CacheNames (SEC-11 / ADR-0011) declares only non-PII lookup caches
    List<String> cacheNames = new ArrayList<>();
    for (Field field : CacheNames.class.getDeclaredFields()) {
      if (Modifier.isStatic(field.getModifiers()) && field.getType() == String.class) {
        cacheNames.add((String) field.get(null));
      }
    }
    assertThat(cacheNames)
        .containsExactlyInAnyOrder(
            "org-unit-tree", "role-permissions", "company-settings", "leave-types");
  }

  private static void assertSecurityHeaders(HttpResponse<String> res) {
    assertThat(res.headers().firstValue("X-Content-Type-Options")).contains("nosniff");
    assertThat(res.headers().firstValue("X-Frame-Options")).contains("DENY");
    assertThat(res.headers().firstValue("Cache-Control"))
        .isPresent()
        .get()
        .asString()
        .containsIgnoringCase("no-store");
  }

  private UUID createCompany() throws Exception {
    String code = "SECH" + SEQ.incrementAndGet() % 10000;
    HttpResponse<String> res =
        admin.post(
            "/api/v1/companies",
            json.writeValueAsString(
                Map.of("code", code, "name", "Company " + code, "employeeCodePrefix", code)));
    assertThat(res.statusCode()).isEqualTo(201);
    return UUID.fromString(json.readTree(res.body()).get("id").asString());
  }

  private UUID createUnit(UUID companyId) throws Exception {
    HttpResponse<String> res =
        admin.post(
            "/api/v1/companies/" + companyId + "/units",
            json.writeValueAsString(
                Map.of(
                    "code", "SU" + SEQ.incrementAndGet() % 100000,
                    "name", "Phòng Bảo mật",
                    "type", "DEPARTMENT")));
    assertThat(res.statusCode()).isEqualTo(201);
    return UUID.fromString(json.readTree(res.body()).get("id").asString());
  }

  private UUID createEmployeeWithSensitiveFields(UUID companyId, UUID unitId) throws Exception {
    long n = SEQ.incrementAndGet();
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("companyId", companyId);
    body.put("unitId", unitId);
    body.put("fullName", "Nguyễn Văn Bảo Mật");
    body.put("dateOfBirth", "1992-03-15");
    body.put("gender", "MALE");
    body.put("nationalId", String.format("%012d", n));
    body.put("phone", String.format("09%08d", n % 100_000_000L));
    body.put("email", "sec-emp-" + n + "@hrm.local");
    body.put("hireDate", "2024-01-01");
    body.put("jobTitle", "Chuyên viên");
    body.put("taxCode", String.format("%010d", n % 10_000_000_000L));
    body.put("socialInsuranceNo", String.format("%010d", (n + 1) % 10_000_000_000L));
    body.put("bankAccount", "0123456789012");
    HttpResponse<String> res = admin.post("/api/v1/employees", json.writeValueAsString(body));
    assertThat(res.statusCode()).isEqualTo(201);
    return UUID.fromString(json.readTree(res.body()).get("id").asString());
  }

  private String createAdminAccount() {
    String email = "sec-admin-" + UUID.randomUUID() + "@hrm.local";
    Account account = new Account(email, passwordEncoder.encode(PASSWORD), AccountStatus.ACTIVE);
    account.grantSystemAdmin();
    accounts.save(account);
    if (organization.groupId() == null) {
      owner.execute(
          "insert into org_group (id, code, name, created_at, updated_at)"
              + " values (gen_random_uuid(), 'DEFAULT', 'Default', now(), now())"
              + " on conflict do nothing");
    }
    return email;
  }

  private ApiClient login(String email) {
    ApiClient c = new ApiClient(port);
    clients.add(c);
    return c.login(email, PASSWORD);
  }
}
