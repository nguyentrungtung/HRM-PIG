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
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.support.ApiClient;
import vn.hrmpig.support.IntegrationTestSupport;
import vn.hrmpig.support.WorkflowNotificationFixture;
import vn.hrmpig.support.WorkflowNotificationFixture.Person;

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

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JsonMapper json;
  @Autowired private OrganizationFacade organization;
  @Autowired private RecordedEvents events;
  @MockitoBean private JavaMailSender mail;

  private WorkflowNotificationFixture fx;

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
    JdbcTemplate owner =
        new JdbcTemplate(
            new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
    fx =
        new WorkflowNotificationFixture(
            port, json, accounts, passwordEncoder, organization.groupId(), owner, SEQ, "dl");
    companyId = fx.newCompany("DL");
    unitId = fx.newUnit(companyId, "Phòng Kinh doanh");
    managerX = fx.newPerson(companyId, unitId, "Trần X", "Quản lý", null);
    delegateY = fx.newPerson(companyId, unitId, "Lê Y", "Quản lý", null);
    colleagueZ = fx.newPerson(companyId, unitId, "Phạm Z", "Quản lý", null);
    staff = fx.newPerson(companyId, unitId, "Nguyễn Nhân Viên", "Nhân viên", managerX.id());
    clientX = fx.login(managerX.email());
    clientY = fx.login(delegateY.email());
    clientZ = fx.login(colleagueZ.email());
    clientStaff = fx.login(staff.email());
    unpaidTypeId = fx.typeId(fx.admin, companyId, "Nghỉ không lương");
  }

  @AfterEach
  void tearDown() {
    fx.close();
  }

  @Test
  void activeDelegationRoutesNewRequestToDelegateAndAllowsApproval() {
    LocalDate today = LocalDate.now(VN_ZONE);
    HttpResponse<String> createdDel =
        createDelegation(clientX, companyId, delegateY.id(), today, today.plusDays(4));
    assertThat(createdDel.statusCode()).as(createdDel.body()).isEqualTo(201);

    JsonNode submitted = fx.submitLeave(clientStaff, companyId, unpaidTypeId);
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
    assertThat(fx.read(approved).get("status").asString()).isEqualTo("APPROVED");
  }

  @Test
  void multiStepAppliesDelegationWhenSecondStepOpensAndSkipsOutsideRange() {
    LocalDate today = LocalDate.now(VN_ZONE);
    String twoStepTypeId = fx.createTwoStepType(companyId, colleagueZ.id(), managerX.id());

    // Submit while X has no active delegation yet (step 1 is Z, step 2 is X)
    JsonNode req = fx.submitTextRequest(clientStaff, companyId, twoStepTypeId);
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

    JsonNode refreshed = fx.read(clientStaff.get("/api/v1/requests/" + reqId));
    JsonNode step2Approver = refreshed.get("steps").get(1).get("approvers").get(0);
    assertThat(step2Approver.get("accountId").asString()).isEqualTo(delegateY.accountId());
    assertThat(step2Approver.get("delegatedFromAccountId").asString())
        .isEqualTo(managerX.accountId());

    // Future delegation [today+5, today+8] must NOT apply today
    String otherCompany = fx.newCompany("DLT");
    String otherUnit = fx.newUnit(otherCompany, "Phòng Test");
    Person x2 = fx.newPerson(otherCompany, otherUnit, "A X2", "Quản lý", null);
    Person y2 = fx.newPerson(otherCompany, otherUnit, "B Y2", "Quản lý", null);
    Person st2 = fx.newPerson(otherCompany, otherUnit, "C NV2", "Nhân viên", x2.id());
    ApiClient clientX2 = fx.login(x2.email());
    ApiClient clientStaff2 = fx.login(st2.email());
    assertThat(
            createDelegation(clientX2, otherCompany, y2.id(), today.plusDays(5), today.plusDays(8))
                .statusCode())
        .isEqualTo(201);
    String unpaid2 = fx.typeId(fx.admin, otherCompany, "Nghỉ không lương");
    JsonNode outOfRange = fx.submitLeave(clientStaff2, otherCompany, unpaid2);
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
    assertThat(fx.read(forwardChain).get("code").asString()).isEqualTo("WORKFLOW_DELEGATION_CHAIN");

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
    assertThat(fx.read(reverseChain).get("code").asString()).isEqualTo("WORKFLOW_DELEGATION_CHAIN");
  }

  @Test
  void validatesDelegationBoundariesAndOverlap() {
    LocalDate today = LocalDate.now(VN_ZONE);
    // Self
    HttpResponse<String> self =
        createDelegation(clientX, companyId, managerX.id(), today, today.plusDays(1));
    assertThat(self.statusCode()).isEqualTo(422);
    assertThat(fx.read(self).get("code").asString()).isEqualTo("WORKFLOW_DELEGATION_SELF");

    // Reversed dates
    HttpResponse<String> reversed =
        createDelegation(clientX, companyId, delegateY.id(), today.plusDays(3), today.plusDays(1));
    assertThat(reversed.statusCode()).isEqualTo(400);

    // Past end date
    HttpResponse<String> past =
        createDelegation(
            clientX, companyId, delegateY.id(), today.minusDays(5), today.minusDays(1));
    assertThat(past.statusCode()).isEqualTo(422);
    assertThat(fx.read(past).get("code").asString()).isEqualTo("WORKFLOW_DELEGATION_PAST_DATE");

    // Cross-company delegate
    String otherCompany = fx.newCompany("DLC");
    String otherUnit = fx.newUnit(otherCompany, "Khác");
    Person outsider = fx.newPerson(otherCompany, otherUnit, "Ngoài", "Quản lý", null);
    HttpResponse<String> cross =
        createDelegation(clientX, companyId, outsider.id(), today, today.plusDays(1));
    assertThat(cross.statusCode()).isEqualTo(422);
    assertThat(fx.read(cross).get("code").asString())
        .isEqualTo("WORKFLOW_DELEGATION_INVALID_DELEGATE");

    // Overlap by same delegator
    assertThat(
            createDelegation(clientX, companyId, delegateY.id(), today, today.plusDays(3))
                .statusCode())
        .isEqualTo(201);
    HttpResponse<String> overlap =
        createDelegation(clientX, companyId, colleagueZ.id(), today.plusDays(2), today.plusDays(5));
    assertThat(overlap.statusCode()).isEqualTo(409);
    assertThat(fx.read(overlap).get("code").asString()).isEqualTo("WORKFLOW_DELEGATION_OVERLAP");
  }

  @Test
  void revokeRestoresOriginalApproverAndRejectsSecondRevokeOrStranger() {
    LocalDate today = LocalDate.now(VN_ZONE);
    JsonNode del =
        fx.read(createDelegation(clientX, companyId, delegateY.id(), today, today.plusDays(3)));
    String delId = del.get("id").asString();

    assertThat(clientY.post("/api/v1/delegations/" + delId + "/revoke", "{}").statusCode())
        .isEqualTo(403);
    HttpResponse<String> revoked = clientX.post("/api/v1/delegations/" + delId + "/revoke", "{}");
    assertThat(revoked.statusCode()).isEqualTo(200);
    assertThat(fx.read(revoked).get("status").asString()).isEqualTo("REVOKED");

    HttpResponse<String> second = clientX.post("/api/v1/delegations/" + delId + "/revoke", "{}");
    assertThat(second.statusCode()).isEqualTo(409);
    assertThat(fx.read(second).get("code").asString())
        .isEqualTo("WORKFLOW_DELEGATION_ALREADY_REVOKED");

    JsonNode req = fx.submitLeave(clientStaff, companyId, unpaidTypeId);
    assertThat(req.get("steps").get(0).get("approvers").get(0).get("accountId").asString())
        .isEqualTo(managerX.accountId());
  }

  @Test
  void delegateWithoutApproveRoleCanOpenInboxAndCannotApproveOwnRequest() {
    LocalDate today = LocalDate.now(VN_ZONE);
    Person plain =
        fx.newPerson(companyId, unitId, "Nhân viên Nhận Uỷ quyền", "Nhân viên", managerX.id());
    ApiClient plainClient = fx.login(plain.email());
    Person plainOther =
        fx.newPerson(companyId, unitId, "Nhân viên Thường", "Nhân viên", managerX.id());
    ApiClient plainOtherClient = fx.login(plainOther.email());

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
    JsonNode staffReq = fx.submitLeave(clientStaff, companyId, unpaidTypeId);
    String staffReqId = staffReq.get("id").asString();
    assertThat(pendingIds(plainClient, companyId)).contains(staffReqId);
    assertThat(
            plainOtherClient
                .get("/api/v1/companies/" + companyId + "/requests/pending-approval")
                .statusCode())
        .isEqualTo(403);

    // When plain submits their own request, it must NOT delegate to plain (stays X)
    JsonNode ownReq = fx.submitLeave(plainClient, companyId, unpaidTypeId);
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
        fx.read(createDelegation(clientX, companyId, delegateY.id(), today, today.plusDays(2)))
            .get("id")
            .asString();

    String otherCompany = fx.newCompany("DLI");
    String otherUnit = fx.newUnit(otherCompany, "Khác");
    Person otherMgr = fx.newPerson(otherCompany, otherUnit, "Khác", "Quản lý", null);
    ApiClient otherClient = fx.login(otherMgr.email());

    assertThat(otherClient.get("/api/v1/companies/" + companyId + "/delegations").statusCode())
        .isEqualTo(404);
    assertThat(otherClient.post("/api/v1/delegations/" + delId + "/revoke", "{}").statusCode())
        .isEqualTo(404);
    JsonNode list = fx.read(otherClient.get("/api/v1/companies/" + otherCompany + "/delegations"));
    assertThat(list.get("given")).isEmpty();
    assertThat(list.get("received")).isEmpty();
  }

  private HttpResponse<String> createDelegation(
      ApiClient client, String company, String delegateEmployeeId, LocalDate from, LocalDate to) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("delegateEmployeeId", delegateEmployeeId);
    body.put("fromDate", from.toString());
    body.put("toDate", to.toString());
    return client.post("/api/v1/companies/" + company + "/delegations", fx.write(body));
  }

  private List<String> pendingIds(ApiClient client, String company) {
    HttpResponse<String> res =
        client.get("/api/v1/companies/" + company + "/requests/pending-approval");
    assertThat(res.statusCode()).as(res.body()).isEqualTo(200);
    List<String> ids = new ArrayList<>();
    fx.read(res).get("content").forEach(r -> ids.add(r.get("id").asString()));
    return ids;
  }
}
