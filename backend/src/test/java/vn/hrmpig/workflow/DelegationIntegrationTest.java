package vn.hrmpig.workflow;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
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

/** US-15 (TASK-030): approval delegations, anti-chaining, dynamic step resolution and RLS. */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
@Import(RecordedEvents.class)
class DelegationIntegrationTest extends IntegrationTestSupport {

  private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
  private static final AtomicLong SEQ = new AtomicLong(990_000_000_000L);
  private static final String PASSWORD = "delegation-test-password"; // kit:allow-secret

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JsonMapper json;
  @Autowired private OrganizationFacade organization;
  @Autowired private RecordedEvents events;
  @MockitoBean private JavaMailSender mail;

  private JdbcTemplate owner;
  private UUID groupId;
  private final List<ApiClient> clients = new ArrayList<>();
  private ApiClient admin;

  private String companyId;
  private String unitId;
  private Person managerX;
  private Person delegateY;
  private Person colleagueZ;
  private Person staff;
  private ApiClient clientX;
  private ApiClient clientY;
  private ApiClient clientZ;
  private ApiClient clientStaff;
  private String unpaidTypeId;

  @BeforeEach
  void setUp() {
    owner =
        new JdbcTemplate(
            new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
    groupId = organization.groupId();
    admin = login(newAccount(true));
    companyId = newCompany("DL");
    unitId = newUnit(companyId, "Phòng Kinh doanh");
    managerX = newPerson(companyId, unitId, "Trần X", "Quản lý", null);
    delegateY = newPerson(companyId, unitId, "Lê Y", "Quản lý", null);
    colleagueZ = newPerson(companyId, unitId, "Phạm Z", "Quản lý", null);
    staff = newPerson(companyId, unitId, "Nguyễn Nhân Viên", "Nhân viên", managerX.id());
    clientX = login(managerX.email());
    clientY = login(delegateY.email());
    clientZ = login(colleagueZ.email());
    clientStaff = login(staff.email());
    unpaidTypeId = typeId(admin, companyId, "Nghỉ không lương");
  }

  @AfterEach
  void tearDown() {
    clients.forEach(ApiClient::close);
  }

  @Test
  void activeDelegationRoutesNewRequestToDelegateAndAllowsApproval() {
    LocalDate today = LocalDate.now(VN_ZONE);
    HttpResponse<String> createdDel =
        createDelegation(clientX, companyId, delegateY.id(), today, today.plusDays(4));
    assertThat(createdDel.statusCode()).as(createdDel.body()).isEqualTo(201);

    JsonNode submitted = submitLeave(clientStaff, companyId, unpaidTypeId);
    String requestId = submitted.get("id").asString();
    JsonNode approver = submitted.get("steps").get(0).get("approvers").get(0);
    assertThat(approver.get("accountId").asString()).isEqualTo(delegateY.accountId());
    assertThat(approver.get("delegatedFromAccountId").asString()).isEqualTo(managerX.accountId());
    assertThat(approver.get("delegatedFromName").asString()).isEqualTo("Trần X");

    assertThat(events.of(RequestSubmitted.class))
        .anySatisfy(e -> {
          assertThat(e.requestId().toString()).isEqualTo(requestId);
          assertThat(e.approverAccountIds())
              .containsExactly(UUID.fromString(delegateY.accountId()));
        });

    assertThat(pendingIds(clientY, companyId)).contains(requestId);
    assertThat(pendingIds(clientX, companyId)).doesNotContain(requestId);

    HttpResponse<String> approved =
        clientY.post("/api/v1/requests/" + requestId + "/approve", "{}");
    assertThat(approved.statusCode()).as(approved.body()).isEqualTo(200);
    assertThat(read(approved).get("status").asString()).isEqualTo("APPROVED");
  }

  @Test
  void multiStepAppliesDelegationWhenSecondStepOpensAndSkipsOutsideRange() {
    LocalDate today = LocalDate.now(VN_ZONE);
    String twoStepTypeId = createTwoStepType(companyId, colleagueZ.id(), managerX.id());

    // Submit while X has no active delegation yet (step 1 is Z, step 2 is X)
    JsonNode req = submitTextRequest(clientStaff, companyId, twoStepTypeId);
    String reqId = req.get("id").asString();
    assertThat(req.get("steps").get(1).get("approvers").get(0).get("accountId").asString())
        .isEqualTo(managerX.accountId());

    // Now X delegates to Y for [today, today+2]; Z approves step 1 -> step 2 opens and resolves Y
    assertThat(
            createDelegation(clientX, companyId, delegateY.id(), today, today.plusDays(2))
                .statusCode())
        .isEqualTo(201);
    assertThat(clientZ.post("/api/v1/requests/" + reqId + "/approve", "{}").statusCode())
        .isEqualTo(200);

    JsonNode refreshed = read(clientStaff.get("/api/v1/requests/" + reqId));
    JsonNode step2Approver = refreshed.get("steps").get(1).get("approvers").get(0);
    assertThat(step2Approver.get("accountId").asString()).isEqualTo(delegateY.accountId());
    assertThat(step2Approver.get("delegatedFromAccountId").asString())
        .isEqualTo(managerX.accountId());

    // Future delegation [today+5, today+8] must NOT apply today
    String otherCompany = newCompany("DL2");
    String otherUnit = newUnit(otherCompany, "Phòng Test");
    Person x2 = newPerson(otherCompany, otherUnit, "A X2", "Quản lý", null);
    Person y2 = newPerson(otherCompany, otherUnit, "B Y2", "Quản lý", null);
    Person st2 = newPerson(otherCompany, otherUnit, "C NV2", "Nhân viên", x2.id());
    ApiClient clientX2 = login(x2.email());
    ApiClient clientStaff2 = login(st2.email());
    assertThat(
            createDelegation(clientX2, otherCompany, y2.id(), today.plusDays(5), today.plusDays(8))
                .statusCode())
        .isEqualTo(201);
    String unpaid2 = typeId(admin, otherCompany, "Nghỉ không lương");
    JsonNode outOfRange = submitLeave(clientStaff2, otherCompany, unpaid2);
    assertThat(outOfRange.get("steps").get(0).get("approvers").get(0).get("accountId").asString())
        .isEqualTo(x2.accountId());
  }

  @Test
  void rejectsChainedDelegationsBothDirections() {
    LocalDate today = LocalDate.now(VN_ZONE);
    // Forward chain: X -> Y [today..today+4], then Y -> Z [today+2..today+5] -> 422 CHAIN
    assertThat(
            createDelegation(clientX, companyId, delegateY.id(), today, today.plusDays(4))
                .statusCode())
        .isEqualTo(201);
    HttpResponse<String> forwardChain =
        createDelegation(clientY, companyId, colleagueZ.id(), today.plusDays(2), today.plusDays(5));
    assertThat(forwardChain.statusCode()).as(forwardChain.body()).isEqualTo(422);
    assertThat(read(forwardChain).get("code").asString()).isEqualTo("WORKFLOW_DELEGATION_CHAIN");

    // Non-overlapping [today+5..today+7] for Y -> Z IS allowed; then Z -> X overlapping
    // [today+5..6]
    // is reverse chain -> 422 CHAIN
    assertThat(
            createDelegation(
                    clientY, companyId, colleagueZ.id(), today.plusDays(5), today.plusDays(7))
                .statusCode())
        .isEqualTo(201);
    HttpResponse<String> reverseChain =
        createDelegation(clientZ, companyId, managerX.id(), today.plusDays(5), today.plusDays(6));
    assertThat(reverseChain.statusCode()).as(reverseChain.body()).isEqualTo(422);
    assertThat(read(reverseChain).get("code").asString()).isEqualTo("WORKFLOW_DELEGATION_CHAIN");
  }

  @Test
  void validatesDelegationBoundariesAndOverlap() {
    LocalDate today = LocalDate.now(VN_ZONE);
    // Self
    HttpResponse<String> self =
        createDelegation(clientX, companyId, managerX.id(), today, today.plusDays(1));
    assertThat(self.statusCode()).isEqualTo(422);
    assertThat(read(self).get("code").asString()).isEqualTo("WORKFLOW_DELEGATION_SELF");

    // Reversed dates
    HttpResponse<String> reversed =
        createDelegation(clientX, companyId, delegateY.id(), today.plusDays(3), today.plusDays(1));
    assertThat(reversed.statusCode()).isEqualTo(400);

    // Past end date
    HttpResponse<String> past =
        createDelegation(
            clientX, companyId, delegateY.id(), today.minusDays(5), today.minusDays(1));
    assertThat(past.statusCode()).isEqualTo(422);
    assertThat(read(past).get("code").asString()).isEqualTo("WORKFLOW_DELEGATION_PAST_DATE");

    // Cross-company delegate
    String otherCompany = newCompany("DLC");
    String otherUnit = newUnit(otherCompany, "Khác");
    Person outsider = newPerson(otherCompany, otherUnit, "Ngoài", "Quản lý", null);
    HttpResponse<String> cross =
        createDelegation(clientX, companyId, outsider.id(), today, today.plusDays(1));
    assertThat(cross.statusCode()).isEqualTo(422);
    assertThat(read(cross).get("code").asString())
        .isEqualTo("WORKFLOW_DELEGATION_INVALID_DELEGATE");

    // Overlap by same delegator
    assertThat(
            createDelegation(clientX, companyId, delegateY.id(), today, today.plusDays(3))
                .statusCode())
        .isEqualTo(201);
    HttpResponse<String> overlap =
        createDelegation(clientX, companyId, colleagueZ.id(), today.plusDays(2), today.plusDays(5));
    assertThat(overlap.statusCode()).isEqualTo(409);
    assertThat(read(overlap).get("code").asString()).isEqualTo("WORKFLOW_DELEGATION_OVERLAP");
  }

  @Test
  void revokeRestoresOriginalApproverAndRejectsSecondRevokeOrStranger() {
    LocalDate today = LocalDate.now(VN_ZONE);
    JsonNode del =
        read(createDelegation(clientX, companyId, delegateY.id(), today, today.plusDays(3)));
    String delId = del.get("id").asString();

    assertThat(clientY.post("/api/v1/delegations/" + delId + "/revoke", "{}").statusCode())
        .isEqualTo(403);
    HttpResponse<String> revoked = clientX.post("/api/v1/delegations/" + delId + "/revoke", "{}");
    assertThat(revoked.statusCode()).isEqualTo(200);
    assertThat(read(revoked).get("status").asString()).isEqualTo("REVOKED");

    HttpResponse<String> second = clientX.post("/api/v1/delegations/" + delId + "/revoke", "{}");
    assertThat(second.statusCode()).isEqualTo(409);
    assertThat(read(second).get("code").asString())
        .isEqualTo("WORKFLOW_DELEGATION_ALREADY_REVOKED");

    JsonNode req = submitLeave(clientStaff, companyId, unpaidTypeId);
    assertThat(req.get("steps").get(0).get("approvers").get(0).get("accountId").asString())
        .isEqualTo(managerX.accountId());
  }

  @Test
  void delegateWithoutApproveRoleCanOpenInboxAndCannotApproveOwnRequest() {
    LocalDate today = LocalDate.now(VN_ZONE);
    Person plain =
        newPerson(companyId, unitId, "Nhân viên Nhận Uỷ quyền", "Nhân viên", managerX.id());
    ApiClient plainClient = login(plain.email());
    Person plainOther =
        newPerson(companyId, unitId, "Nhân viên Thường", "Nhân viên", managerX.id());
    ApiClient plainOtherClient = login(plainOther.email());

    // Plain employee without delegation gets 403 on pending-approval
    assertThat(
            plainClient
                .get("/api/v1/companies/" + companyId + "/requests/pending-approval")
                .statusCode())
        .isEqualTo(403);

    // X delegates to plain; staff submits -> plain receives it and can open pending-approval
    assertThat(
            createDelegation(clientX, companyId, plain.id(), today, today.plusDays(2)).statusCode())
        .isEqualTo(201);
    JsonNode staffReq = submitLeave(clientStaff, companyId, unpaidTypeId);
    String staffReqId = staffReq.get("id").asString();
    assertThat(pendingIds(plainClient, companyId)).contains(staffReqId);
    assertThat(
            plainOtherClient
                .get("/api/v1/companies/" + companyId + "/requests/pending-approval")
                .statusCode())
        .isEqualTo(403);

    // When plain submits their own request, it must NOT delegate to plain (stays X)
    JsonNode ownReq = submitLeave(plainClient, companyId, unpaidTypeId);
    assertThat(ownReq.get("steps").get(0).get("approvers").get(0).get("accountId").asString())
        .isEqualTo(managerX.accountId());
  }

  @Test
  void concurrentChainCreationAllowsOnlyOne() throws Exception {
    LocalDate today = LocalDate.now(VN_ZONE);
    CountDownLatch ready = new CountDownLatch(2);
    CountDownLatch go = new CountDownLatch(1);
    try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
      Future<Integer> f1 =
          pool.submit(() -> {
            ready.countDown();
            go.await();
            return createDelegation(clientX, companyId, delegateY.id(), today, today.plusDays(3))
                .statusCode();
          });
      Future<Integer> f2 =
          pool.submit(() -> {
            ready.countDown();
            go.await();
            return createDelegation(clientY, companyId, colleagueZ.id(), today, today.plusDays(3))
                .statusCode();
          });
      ready.await();
      go.countDown();
      List<Integer> codes = List.of(f1.get(), f2.get());
      assertThat(codes).containsExactlyInAnyOrder(201, 422);
    }
  }

  @Test
  void enforcesCompanyIsolationOnDelegations() {
    LocalDate today = LocalDate.now(VN_ZONE);
    String delId =
        read(createDelegation(clientX, companyId, delegateY.id(), today, today.plusDays(2)))
            .get("id")
            .asString();

    String otherCompany = newCompany("DLI");
    String otherUnit = newUnit(otherCompany, "Khác");
    Person otherMgr = newPerson(otherCompany, otherUnit, "Khác", "Quản lý", null);
    ApiClient otherClient = login(otherMgr.email());

    assertThat(otherClient.get("/api/v1/companies/" + companyId + "/delegations").statusCode())
        .isEqualTo(404);
    assertThat(otherClient.post("/api/v1/delegations/" + delId + "/revoke", "{}").statusCode())
        .isEqualTo(404);
    JsonNode list = read(otherClient.get("/api/v1/companies/" + otherCompany + "/delegations"));
    assertThat(list.get("given")).isEmpty();
    assertThat(list.get("received")).isEmpty();
  }

  private HttpResponse<String> createDelegation(
      ApiClient client, String company, String delegateEmployeeId, LocalDate from, LocalDate to) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("delegateEmployeeId", delegateEmployeeId);
    body.put("fromDate", from.toString());
    body.put("toDate", to.toString());
    return client.post("/api/v1/companies/" + company + "/delegations", write(body));
  }

  private List<String> pendingIds(ApiClient client, String company) {
    HttpResponse<String> res =
        client.get("/api/v1/companies/" + company + "/requests/pending-approval");
    assertThat(res.statusCode()).as(res.body()).isEqualTo(200);
    List<String> ids = new ArrayList<>();
    read(res).get("content").forEach(r -> ids.add(r.get("id").asString()));
    return ids;
  }

  private JsonNode submitLeave(ApiClient client, String company, String typeId) {
    String periodId = fieldId(admin, typeId, "Từ ngày – đến ngày");
    String daysId = fieldId(admin, typeId, "Số ngày nghỉ");
    Map<String, Object> values = new LinkedHashMap<>();
    values.put(periodId, "2026-04-06/2026-04-07");
    values.put(daysId, "2");
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("requestTypeId", typeId);
    body.put("values", values);
    HttpResponse<String> res =
        client.post("/api/v1/companies/" + company + "/requests", write(body));
    assertThat(res.statusCode()).as(res.body()).isEqualTo(201);
    return read(res);
  }

  private JsonNode submitTextRequest(ApiClient client, String company, String typeId) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("requestTypeId", typeId);
    body.put("values", Map.of());
    HttpResponse<String> res =
        client.post("/api/v1/companies/" + company + "/requests", write(body));
    assertThat(res.statusCode()).as(res.body()).isEqualTo(201);
    return read(res);
  }

  private String createTwoStepType(String company, String emp1, String emp2) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("name", "Đơn 2 bước " + UUID.randomUUID().toString().substring(0, 6));
    body.put("description", "Kiểm thử uỷ quyền nhiều bước");
    body.put(
        "fields",
        List.of(Map.of("label", "Lý do", "type", "TEXT", "required", false, "options", List.of())));
    body.put(
        "steps",
        List.of(
            Map.of("approverKind", "EMPLOYEE", "approverEmployeeId", emp1),
            Map.of("approverKind", "EMPLOYEE", "approverEmployeeId", emp2)));
    HttpResponse<String> created =
        admin.post("/api/v1/companies/" + company + "/request-types", write(body));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    String id = read(created).get("id").asString();
    long version = read(created).get("version").asLong();
    HttpResponse<String> activated =
        admin.post("/api/v1/request-types/" + id + "/activate", "{\"version\":" + version + "}");
    assertThat(activated.statusCode()).as(activated.body()).isEqualTo(200);
    return id;
  }

  private String fieldId(ApiClient client, String typeId, String label) {
    JsonNode type = read(client.get("/api/v1/request-types/" + typeId));
    for (JsonNode f : type.get("fields")) {
      if (f.get("label").asString().equals(label)) {
        return f.get("id").asString();
      }
    }
    throw new AssertionError("Missing field: " + label);
  }

  private String typeId(ApiClient client, String company, String name) {
    for (JsonNode type : read(client.get("/api/v1/companies/" + company + "/request-types"))) {
      if (type.get("name").asString().equals(name)) {
        return type.get("id").asString();
      }
    }
    throw new AssertionError("Missing type: " + name);
  }

  private String newCompany(String prefix) {
    long seq = SEQ.incrementAndGet();
    String code = prefix + (seq % 100000);
    HttpResponse<String> created =
        admin.post(
            "/api/v1/companies",
            "{\"code\":\"%s\",\"name\":\"Công ty %s\",\"employeeCodePrefix\":\"%s\"}"
                .formatted(code, code, code));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    return read(created).get("id").asString();
  }

  private String newUnit(String company, String name) {
    String code = "U" + (SEQ.incrementAndGet() % 1_000_000L);
    HttpResponse<String> created =
        admin.post(
            "/api/v1/companies/" + company + "/units",
            "{\"code\":\"%s\",\"name\":\"%s\",\"type\":\"DEPARTMENT\"}".formatted(code, name));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    return read(created).get("id").asString();
  }

  private Person newPerson(
      String company, String unit, String fullName, String role, String managerId) {
    String email = "dl-" + UUID.randomUUID() + "@example.com";
    Account account =
        accounts.save(new Account(email, passwordEncoder.encode(PASSWORD), AccountStatus.ACTIVE));
    String roleId = roleId(company, role);
    owner.update(
        "insert into iam_role_assignment (id, group_id, company_id, account_id, role_id,"
            + " unit_id, created_at, updated_at, version) values (?::uuid, ?, ?::uuid, ?::uuid,"
            + " ?::uuid, null, now(), now(), 0)",
        UUID.randomUUID().toString(),
        groupId,
        company,
        account.getId().toString(),
        roleId);
    Map<String, Object> p = new LinkedHashMap<>();
    p.put("companyId", company);
    p.put("unitId", unit);
    p.put("fullName", fullName);
    p.put("dateOfBirth", "1991-04-01");
    p.put("gender", "MALE");
    p.put("nationalId", String.format("%012d", SEQ.incrementAndGet()));
    p.put("phone", "0912345678");
    p.put("email", email);
    p.put("hireDate", "2024-01-02");
    p.put("jobTitle", role);
    p.put("managerId", managerId);
    HttpResponse<String> created = admin.post("/api/v1/employees", write(p));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    return new Person(read(created).get("id").asString(), account.getId().toString(), email);
  }

  private String roleId(String company, String name) {
    for (JsonNode role : read(admin.get("/api/v1/companies/" + company + "/roles"))) {
      if (role.get("name").asString().equals(name)) {
        return role.get("id").asString();
      }
    }
    throw new AssertionError("Missing role: " + name);
  }

  private String newAccount(boolean systemAdmin) {
    String email = "dl-admin-" + UUID.randomUUID() + "@example.com";
    Account account = new Account(email, passwordEncoder.encode(PASSWORD), AccountStatus.ACTIVE);
    if (systemAdmin) {
      account.grantSystemAdmin();
    }
    accounts.save(account);
    return email;
  }

  private ApiClient login(String email) {
    ApiClient client = new ApiClient(port).login(email, PASSWORD);
    clients.add(client);
    return client;
  }

  private JsonNode read(HttpResponse<String> response) {
    return json.readTree(response.body());
  }

  private String write(Object body) {
    return json.writeValueAsString(body);
  }

  private record Person(String id, String accountId, String email) {}
}
