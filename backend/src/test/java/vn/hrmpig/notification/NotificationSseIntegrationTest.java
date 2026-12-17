package vn.hrmpig.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.reset;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.redis.RedisKeys;
import vn.hrmpig.shared.redis.RedisPubSub;
import vn.hrmpig.support.ApiClient;
import vn.hrmpig.support.IntegrationTestSupport;
import vn.hrmpig.support.WorkflowNotificationFixture;
import vn.hrmpig.support.WorkflowNotificationFixture.Person;

/** TASK-088 / ADR-0024: Real-time notification SSE over Redis Pub/Sub. */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
class NotificationSseIntegrationTest extends IntegrationTestSupport {

  private static final AtomicLong SEQ = new AtomicLong(995_000_000_000L);
  private static final String PUBSUB_CHANNEL = RedisKeys.PUBSUB_PREFIX + "notifications";

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JsonMapper json;
  @Autowired private OrganizationFacade organization;
  @Autowired private RedisPubSub redisPubSub;
  @MockitoBean private JavaMailSender mail;

  private final List<SseClient> openStreams = new ArrayList<>();
  private final List<AutoCloseable> subscriptions = new ArrayList<>();

  private WorkflowNotificationFixture fx;
  private String companyId;
  private Person hr;
  private Person manager;
  private Person staff;
  private ApiClient hrClient;
  private ApiClient managerClient;
  private ApiClient staffClient;

  @BeforeEach
  void setUp() {
    reset(mail);
    doNothing().when(mail).send(any(SimpleMailMessage.class));
    JdbcTemplate owner =
        new JdbcTemplate(
            new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
    fx =
        new WorkflowNotificationFixture(
            port, json, accounts, passwordEncoder, organization.groupId(), owner, SEQ, "sse");
    companyId = fx.newCompany("SS");
    String unitId = fx.newUnit(companyId, "Phòng Kỹ thuật");
    hr = fx.newPerson(companyId, unitId, "Nguyễn HR", "HR", null);
    manager = fx.newPerson(companyId, unitId, "Trần Quản Lý", "Quản lý", null);
    staff = fx.newPerson(companyId, unitId, "Phạm Nhân Viên", "Nhân viên", manager.id());
    hrClient = fx.login(hr.email());
    managerClient = fx.login(manager.email());
    staffClient = fx.login(staff.email());
  }

  @AfterEach
  void tearDown() {
    for (SseClient stream : openStreams) {
      stream.close();
    }
    openStreams.clear();
    for (AutoCloseable sub : subscriptions) {
      try {
        sub.close();
      } catch (Exception ignored) {
        // best-effort cleanup
      }
    }
    subscriptions.clear();
    fx.close();
  }

  @Test
  void announcementPublishPushesSseEventToConnectedRecipient() throws Exception {
    SseClient staffStream = connect(staffClient, companyId);
    assertThat(staffStream.header("X-Accel-Buffering")).isEqualTo("no");
    assertThat(staffStream.header(HttpHeaders.CACHE_CONTROL)).contains("no-cache");
    assertThat(staffStream.awaitEvent("connected", Duration.ofSeconds(5))).isNotNull();

    String body =
        "{\"title\":\"Lịch nghỉ lễ quốc khánh\",\"content\":\"<p>Toàn công ty nghỉ lễ</p>\","
            + "\"targetType\":\"COMPANY\",\"attachmentIds\":[]}";
    HttpResponse<String> published =
        hrClient.post("/api/v1/companies/" + companyId + "/announcements", body);
    assertThat(published.statusCode()).isEqualTo(201);

    SseMessage msg = staffStream.awaitEvent("notification", Duration.ofSeconds(5));
    assertThat(msg).isNotNull();
    JsonNode payload = json.readTree(msg.data());
    assertThat(payload.get("reason").asString()).isEqualTo("CREATED");
    assertThat(payload.get("kind").asString()).isEqualTo("ANNOUNCEMENT");
    assertThat(msg.data()).doesNotContain("Lịch nghỉ lễ");
    assertThat(unreadCount(staffClient, companyId)).isGreaterThanOrEqualTo(1);
  }

  @Test
  void workflowSubmitAndApprovePushSseAfterCommit() throws Exception {
    String oneStepType = fx.createTwoStepType(companyId, manager.id(), manager.id());
    SseClient managerStream = connect(managerClient, companyId);
    SseClient staffStream = connect(staffClient, companyId);
    assertThat(managerStream.awaitEvent("connected", Duration.ofSeconds(5))).isNotNull();
    assertThat(staffStream.awaitEvent("connected", Duration.ofSeconds(5))).isNotNull();

    String reqId = fx.submitTextRequest(staffClient, companyId, oneStepType).get("id").asString();
    SseMessage assigned = managerStream.awaitEvent("notification", Duration.ofSeconds(5));
    assertThat(assigned).isNotNull();
    JsonNode assignedJson = json.readTree(assigned.data());
    assertThat(assignedJson.get("reason").asString()).isEqualTo("CREATED");
    assertThat(assignedJson.get("kind").asString()).isEqualTo("REQUEST_ASSIGNED");
    // Data is already committed before SSE arrived
    assertThat(unreadCount(managerClient, companyId)).isGreaterThanOrEqualTo(1);

    assertThat(managerClient.post("/api/v1/requests/" + reqId + "/approve", "{}").statusCode())
        .isEqualTo(200);
    assertThat(managerClient.post("/api/v1/requests/" + reqId + "/approve", "{}").statusCode())
        .isEqualTo(200);

    SseMessage approved = staffStream.awaitEvent("notification", Duration.ofSeconds(5));
    assertThat(approved).isNotNull();
    JsonNode approvedJson = json.readTree(approved.data());
    assertThat(approvedJson.get("reason").asString()).isEqualTo("CREATED");
    assertThat(approvedJson.get("kind").asString()).isEqualTo("REQUEST_APPROVED");
    assertThat(unreadCount(staffClient, companyId)).isGreaterThanOrEqualTo(1);
  }

  @Test
  void markReadAnnouncementOpenAndReadAllBroadcastToAllTabs() throws Exception {
    // Publish three announcements so staff has 3 unread notifications
    HttpResponse<String> ann1 =
        hrClient.post(
            "/api/v1/companies/" + companyId + "/announcements",
            "{\"title\":\"Thông báo 1\",\"content\":\"<p>Nội dung 1</p>\","
                + "\"targetType\":\"COMPANY\",\"attachmentIds\":[]}");
    HttpResponse<String> ann2 =
        hrClient.post(
            "/api/v1/companies/" + companyId + "/announcements",
            "{\"title\":\"Thông báo 2\",\"content\":\"<p>Nội dung 2</p>\","
                + "\"targetType\":\"COMPANY\",\"attachmentIds\":[]}");
    HttpResponse<String> ann3 =
        hrClient.post(
            "/api/v1/companies/" + companyId + "/announcements",
            "{\"title\":\"Thông báo 3\",\"content\":\"<p>Nội dung 3</p>\","
                + "\"targetType\":\"COMPANY\",\"attachmentIds\":[]}");
    assertThat(ann1.statusCode()).isEqualTo(201);
    assertThat(ann2.statusCode()).isEqualTo(201);
    assertThat(ann3.statusCode()).isEqualTo(201);
    String ann1Id = fx.read(ann1).get("id").asString();

    // Open 2 concurrent tabs for staff
    SseClient tab1 = connect(staffClient, companyId);
    SseClient tab2 = connect(staffClient, companyId);
    assertThat(tab1.awaitEvent("connected", Duration.ofSeconds(5))).isNotNull();
    assertThat(tab2.awaitEvent("connected", Duration.ofSeconds(5))).isNotNull();

    // 1. Open announcement detail in tab1 -> marks its notification read -> tab2 receives READ
    assertThat(staffClient.get("/api/v1/announcements/" + ann1Id).statusCode()).isEqualTo(200);
    SseMessage readFromAnn = tab2.awaitEvent("notification", Duration.ofSeconds(5));
    assertThat(readFromAnn).isNotNull();
    assertThat(json.readTree(readFromAnn.data()).get("reason").asString()).isEqualTo("READ");

    // 2. Mark one notification read via POST /notifications/{id}/read -> tab2 receives READ
    JsonNode unreadPage =
        fx.read(
            staffClient.get(
                "/api/v1/companies/"
                    + companyId
                    + "/notifications?unreadOnly=true&page=0&size=20"));
    String singleId = unreadPage.get("content").get(0).get("id").asString();
    assertThat(staffClient.post("/api/v1/notifications/" + singleId + "/read", "{}").statusCode())
        .isEqualTo(200);
    SseMessage readSingle = tab2.awaitEvent("notification", Duration.ofSeconds(5));
    assertThat(readSingle).isNotNull();
    JsonNode readSingleJson = json.readTree(readSingle.data());
    assertThat(readSingleJson.get("reason").asString()).isEqualTo("READ");
    assertThat(readSingleJson.get("notificationId").asString()).isEqualTo(singleId);

    // 3. Mark all read -> both tabs receive READ
    assertThat(
            staffClient
                .post("/api/v1/companies/" + companyId + "/notifications/read-all", "{}")
                .statusCode())
        .isEqualTo(200);
    SseMessage readAllTab2 = tab2.awaitEvent("notification", Duration.ofSeconds(5));
    assertThat(readAllTab2).isNotNull();
    assertThat(json.readTree(readAllTab2.data()).get("reason").asString()).isEqualTo("READ");
    assertThat(unreadCount(staffClient, companyId)).isZero();
  }

  @Test
  void redisPubSubFansOutOnlyToMatchingCompanyAndAccountWithoutPii() throws Exception {
    List<String> rawPubSub = new CopyOnWriteArrayList<>();
    subscriptions.add(redisPubSub.subscribe(PUBSUB_CHANNEL, rawPubSub::add));

    SseClient staffStream = connect(staffClient, companyId);
    SseClient managerStream = connect(managerClient, companyId);
    assertThat(staffStream.awaitEvent("connected", Duration.ofSeconds(5))).isNotNull();
    assertThat(managerStream.awaitEvent("connected", Duration.ofSeconds(5))).isNotNull();

    // Publish an announcement and inspect raw Redis Pub/Sub payload for zero PII
    assertThat(
            hrClient
                .post(
                    "/api/v1/companies/" + companyId + "/announcements",
                    "{\"title\":\"Bí mật nội bộ XYZ\",\"content\":\"<p>Nguyễn HR gửi bí mật</p>\","
                        + "\"targetType\":\"COMPANY\",\"attachmentIds\":[]}")
                .statusCode())
        .isEqualTo(201);
    await().atMost(Duration.ofSeconds(5)).until(() -> !rawPubSub.isEmpty());
    assertThat(rawPubSub.getFirst())
        .doesNotContain("Bí mật")
        .doesNotContain("Nguyễn HR")
        .contains(companyId);

    // Drain initial announcement event from both streams
    assertThat(staffStream.awaitEvent("notification", Duration.ofSeconds(5))).isNotNull();
    assertThat(managerStream.awaitEvent("notification", Duration.ofSeconds(5))).isNotNull();

    // Simulate another backend instance publishing directly to Redis Pub/Sub only for staff
    String simulated =
        """
        {"companyId":"%s","recipientAccountIds":["%s"],"event":{"reason":"CREATED",\
        "kind":"EVENT_REMINDER","notificationId":null,"occurredAt":"%s"}}
        """
            .formatted(companyId, staff.accountId(), Instant.now());
    redisPubSub.publish(PUBSUB_CHANNEL, simulated);

    SseMessage delivered = staffStream.awaitEvent("notification", Duration.ofSeconds(5));
    assertThat(delivered).isNotNull();
    assertThat(json.readTree(delivered.data()).get("kind").asString()).isEqualTo("EVENT_REMINDER");
    // Manager must NOT receive staff's targeted Redis message
    assertThat(managerStream.awaitEvent("notification", Duration.ofMillis(400))).isNull();
  }

  @Test
  void enforcesAuthTenantIsolationAndClosesStreamOnLogoutRevokeAndLock() throws Exception {
    // 1. Unauthenticated -> 401
    try (ApiClient anon = new ApiClient(port)) {
      HttpResponse<InputStream> unauth =
          anon.openStream("/api/v1/companies/" + companyId + "/notifications/stream");
      try (InputStream body = unauth.body()) {
        assertThat(unauth.statusCode()).isEqualTo(401);
      }
    }

    // 2. Outsider from another company -> 404 (not 406 even with Accept: text/event-stream)
    String otherCompany = fx.newCompany("SO");
    String otherUnit = fx.newUnit(otherCompany, "Khác");
    Person outsider = fx.newPerson(otherCompany, otherUnit, "Ngoài", "Nhân viên", null);
    ApiClient outsiderClient = fx.login(outsider.email());
    HttpResponse<InputStream> crossTenant =
        outsiderClient.openStream("/api/v1/companies/" + companyId + "/notifications/stream");
    try (InputStream body = crossTenant.body()) {
      assertThat(crossTenant.statusCode()).isEqualTo(404);
    }

    // 3. Logout closes open SSE stream immediately
    ApiClient logoutClient = fx.login(staff.email());
    SseClient logoutStream = connect(logoutClient, companyId);
    assertThat(logoutStream.awaitEvent("connected", Duration.ofSeconds(5))).isNotNull();
    assertThat(logoutClient.post("/api/v1/auth/logout", "{}").statusCode()).isEqualTo(204);
    assertThat(logoutStream.awaitClosed(Duration.ofSeconds(5))).isTrue();

    // 4. Locking account immediately kills active sessions + closes open SSE stream
    Person victim =
        fx.newPerson(
            companyId, fx.newUnit(companyId, "Phòng Khoá"), "Bị Khoá", "Nhân viên", manager.id());
    ApiClient victimClient = fx.login(victim.email());
    SseClient victimStream = connect(victimClient, companyId);
    assertThat(victimStream.awaitEvent("connected", Duration.ofSeconds(5))).isNotNull();

    assertThat(fx.admin.post("/api/v1/accounts/" + victim.accountId() + "/lock", "{}").statusCode())
        .isEqualTo(204);
    assertThat(victimStream.awaitClosed(Duration.ofSeconds(5))).isTrue();
    assertThat(victimClient.get("/api/v1/auth/me").statusCode()).isEqualTo(401);
  }

  private SseClient connect(ApiClient client, String company) {
    HttpResponse<InputStream> response =
        client.openStream("/api/v1/companies/" + company + "/notifications/stream");
    assertThat(response.statusCode()).isEqualTo(200);
    SseClient sse = new SseClient(response);
    openStreams.add(sse);
    return sse;
  }

  private long unreadCount(ApiClient client, String company) {
    HttpResponse<String> res =
        client.get("/api/v1/companies/" + company + "/notifications/unread-count");
    assertThat(res.statusCode()).isEqualTo(200);
    return fx.read(res).get("count").asLong();
  }

  private record SseMessage(String event, String data) {}

  private static final class SseClient implements AutoCloseable {
    private final HttpResponse<InputStream> response;
    private final BlockingQueue<SseMessage> events = new LinkedBlockingQueue<>();
    private final AtomicBoolean eof = new AtomicBoolean();
    private final Thread reader;

    SseClient(HttpResponse<InputStream> response) {
      this.response = response;
      this.reader = Thread.ofVirtual().start(this::readLoop);
    }

    String header(String name) {
      return response.headers().firstValue(name).orElse(null);
    }

    SseMessage awaitEvent(String expectedName, Duration timeout) throws InterruptedException {
      long deadline = System.nanoTime() + timeout.toNanos();
      while (System.nanoTime() < deadline) {
        long remainingMs = TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime());
        if (remainingMs <= 0) {
          return null;
        }
        SseMessage msg = events.poll(remainingMs, TimeUnit.MILLISECONDS);
        if (msg != null && expectedName.equals(msg.event())) {
          return msg;
        }
      }
      return null;
    }

    boolean awaitClosed(Duration timeout) throws InterruptedException {
      long deadline = System.nanoTime() + timeout.toNanos();
      while (!eof.get() && System.nanoTime() < deadline) {
        Thread.sleep(25);
      }
      return eof.get();
    }

    private void readLoop() {
      try (BufferedReader br =
          new BufferedReader(new InputStreamReader(response.body(), StandardCharsets.UTF_8))) {
        String eventName = "message";
        StringBuilder data = new StringBuilder();
        String line;
        while ((line = br.readLine()) != null) {
          if (line.isEmpty()) {
            if (!data.isEmpty()) {
              events.offer(new SseMessage(eventName, data.toString()));
              data.setLength(0);
            }
            eventName = "message";
          } else if (line.startsWith("event:")) {
            eventName = line.substring(6).trim();
          } else if (line.startsWith("data:")) {
            if (!data.isEmpty()) {
              data.append('\n');
            }
            data.append(line.substring(5).trim());
          }
        }
      } catch (IOException ignored) {
        // stream closed by server or tearDown
      } finally {
        eof.set(true);
      }
    }

    @Override
    public void close() {
      try {
        response.body().close();
      } catch (IOException ignored) {
        // ignore close failure in teardown
      }
      reader.interrupt();
    }
  }
}
