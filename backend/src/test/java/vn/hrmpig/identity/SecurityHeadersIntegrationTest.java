package vn.hrmpig.identity;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import vn.hrmpig.shared.cache.CacheNames;
import vn.hrmpig.support.AbstractApiIntegrationTest;
import vn.hrmpig.support.HrFixture;

/**
 * SEC-05, SEC-06, SEC-11 (TASK-045 TC-02): backend security headers, no-store on sensitive PII
 * responses, rejection of untrusted CORS origins, and non-PII cache boundary.
 */
class SecurityHeadersIntegrationTest extends AbstractApiIntegrationTest {

  @Test
  void enforcesSecurityHeadersNoStoreAndRejectsUntrustedOrigin() throws Exception {
    String suffix = HrFixture.suffix();
    String companyId = fx.newCompany("S" + suffix.substring(0, 5));
    String unitId = fx.newUnit(companyId, "U" + suffix.substring(0, 5), "Phòng Bảo mật");
    Map<String, Object> profile =
        HrFixture.profile(companyId, unitId, HrFixture.nationalId(), HrFixture.email());
    profile.put("taxCode", "0123456789");
    profile.put("socialInsuranceNo", "9876543210");
    profile.put("bankAccount", "0123456789012");
    HttpResponse<String> created = fx.admin().post("/api/v1/employees", fx.write(profile));
    assertThat(created.statusCode()).isEqualTo(201);
    String employeeId = fx.read(created).get("id").asString();

    // 1. Sensitive employee record endpoint sets nosniff, X-Frame-Options: DENY, no-store
    HttpResponse<String> sensitiveRes = fx.admin().get("/api/v1/employees/" + employeeId);
    assertThat(sensitiveRes.statusCode()).isEqualTo(200);
    assertThat(fx.read(sensitiveRes).get("sensitiveMasked").asBoolean()).isFalse();
    assertSecurityHeaders(sensitiveRes);

    // 2. Authenticated session endpoint also carries nosniff, DENY, no-store
    HttpResponse<String> meRes = fx.admin().get("/api/v1/auth/me");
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
}
