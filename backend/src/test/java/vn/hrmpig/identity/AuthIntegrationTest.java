package vn.hrmpig.identity;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import vn.hrmpig.identity.internal.entity.Account;
import vn.hrmpig.identity.internal.entity.AccountStatus;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.identity.internal.service.AdminSeeder;

/** Login, logout and security errors over real HTTP, PostgreSQL and Redis (TASK-012). */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.identity.admin.email=admin@example.com",
      "app.identity.admin.initial-password=" + AuthIntegrationTest.ADMIN_PASSWORD,
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false"
    })
@Testcontainers
class AuthIntegrationTest {

  static final String ADMIN_PASSWORD =
      "admin-password-for-tests"; // test-only fixture, kit:allow-secret
  private static final String ADMIN = "admin@example.com";

  @Container @ServiceConnection
  static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

  @Container
  @ServiceConnection(name = "redis")
  static final GenericContainer<?> REDIS =
      new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private AdminSeeder seeder;

  private CookieManager cookies;
  private HttpClient http;

  @BeforeEach
  void newBrowser() {
    cookies = new CookieManager();
    http = HttpClient.newBuilder().cookieHandler(cookies).build();
  }

  @AfterEach
  void closeBrowser() {
    http.close();
  }

  @Test
  void loginWithValidCredentialsCreatesSession() throws Exception {
    csrf();
    HttpResponse<String> login = login(ADMIN, ADMIN_PASSWORD, true);

    assertThat(login.statusCode()).isEqualTo(204);
    assertThat(login.headers().allValues("Set-Cookie"))
        .anySatisfy(c -> assertThat(c).startsWith("SESSION=").containsIgnoringCase("HttpOnly"));
    HttpResponse<String> me = get("/api/v1/auth/me");
    assertThat(me.statusCode()).isEqualTo(200);
    assertThat(me.body()).contains("\"email\":\"" + ADMIN + "\"").doesNotContain("password");
  }

  @Test
  void wrongPasswordAndUnknownEmailGiveSameError() throws Exception {
    csrf();
    HttpResponse<String> wrongPassword = login(ADMIN, "not-the-password", true);
    HttpResponse<String> unknownEmail = login("nobody@example.com", "not-the-password", true);

    assertThat(wrongPassword.statusCode()).isEqualTo(401);
    assertThat(wrongPassword.body()).contains("\"code\":\"IDENTITY_BAD_CREDENTIALS\"");
    assertThat(withoutVolatileFields(unknownEmail.body()))
        .isEqualTo(withoutVolatileFields(wrongPassword.body()));
    login(ADMIN, ADMIN_PASSWORD, true); // reset the admin counter for other tests
  }

  @Test
  void lockedAfterFiveConsecutiveFailures() throws Exception {
    String email = "locked@example.com";
    accounts.save(
        new Account(email, passwordEncoder.encode("right-password"), AccountStatus.ACTIVE));
    csrf();
    for (int i = 0; i < 5; i++) {
      assertThat(login(email, "wrong-password", true).statusCode()).isEqualTo(401);
    }

    HttpResponse<String> sixth = login(email, "right-password", true);

    assertThat(sixth.statusCode()).isEqualTo(401);
    assertThat(sixth.body()).contains("\"code\":\"IDENTITY_ACCOUNT_LOCKED\"");
  }

  @Test
  void concurrentFailuresAreAllCounted() throws Exception {
    String email = "parallel@example.com";
    accounts.save(
        new Account(email, passwordEncoder.encode("right-password"), AccountStatus.ACTIVE));
    csrf();
    List<CompletableFuture<HttpResponse<String>>> attempts = new ArrayList<>();
    for (int i = 0; i < 8; i++) {
      attempts.add(
          CompletableFuture.supplyAsync(() -> {
            try {
              return login(email, "wrong-password", true);
            } catch (Exception e) {
              throw new IllegalStateException(e);
            }
          }));
    }

    assertThat(attempts).allSatisfy(a -> assertThat(a.join().statusCode()).isEqualTo(401));
    assertThat(accounts.findByEmailIgnoreCase(email))
        .hasValueSatisfying(a -> assertThat(a.getLockedUntil()).isNotNull());
  }

  @Test
  void protectedEndpointWithoutSessionReturns401Problem() throws Exception {
    HttpResponse<String> me = get("/api/v1/auth/me");

    assertThat(me.statusCode()).isEqualTo(401);
    assertThat(me.headers().firstValue("Content-Type"))
        .hasValueSatisfying(t -> assertThat(t).startsWith("application/problem+json"));
    assertThat(me.body())
        .contains("\"code\":\"COMMON_UNAUTHENTICATED\"")
        .contains("\"correlationId\"");
  }

  @Test
  void postWithoutCsrfTokenReturns403Problem() throws Exception {
    HttpResponse<String> login = login(ADMIN, ADMIN_PASSWORD, false);

    assertThat(login.statusCode()).isEqualTo(403);
    assertThat(login.body()).contains("\"code\":\"COMMON_FORBIDDEN\"");
  }

  @Test
  void logoutInvalidatesSession() throws Exception {
    csrf();
    assertThat(login(ADMIN, ADMIN_PASSWORD, true).statusCode()).isEqualTo(204);

    HttpResponse<String> logout = post("/api/v1/auth/logout", "", true);

    assertThat(logout.statusCode()).isEqualTo(204);
    assertThat(get("/api/v1/auth/me").statusCode()).isEqualTo(401);
  }

  @Test
  void seedsAdminOnceWithArgon2Hash() throws Exception {
    seeder.run(null);

    assertThat(accounts.findAll())
        .filteredOn(a -> a.getEmail().equals(ADMIN))
        .singleElement()
        .satisfies(a -> assertThat(a.getPasswordHash()).startsWith("{argon2}$argon2id$"));
  }

  private void csrf() throws Exception {
    assertThat(get("/api/v1/auth/csrf").statusCode()).isEqualTo(204);
  }

  private HttpResponse<String> login(String email, String password, boolean withCsrf)
      throws Exception {
    String body = "{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password);
    return post("/api/v1/auth/login", body, withCsrf);
  }

  private HttpResponse<String> get(String path) throws Exception {
    return http.send(
        HttpRequest.newBuilder(uri(path)).build(), HttpResponse.BodyHandlers.ofString());
  }

  private HttpResponse<String> post(String path, String json, boolean withCsrf) throws Exception {
    HttpRequest.Builder request =
        HttpRequest.newBuilder(uri(path))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(json));
    if (withCsrf) {
      request.header("X-XSRF-TOKEN", xsrfToken());
    }
    return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
  }

  private String xsrfToken() {
    return cookies.getCookieStore().getCookies().stream()
        .filter(c -> c.getName().equals("XSRF-TOKEN"))
        .map(HttpCookie::getValue)
        .findFirst()
        .orElseThrow();
  }

  private URI uri(String path) {
    return URI.create("http://localhost:" + port + path);
  }

  private static String withoutVolatileFields(String problem) {
    return problem.replaceAll("\"(correlationId|instance)\":\"[^\"]*\"", "");
  }
}
