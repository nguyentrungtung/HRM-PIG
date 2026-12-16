package vn.hrmpig.onboarding;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.support.ApiClient;
import vn.hrmpig.support.HrFixture;
import vn.hrmpig.support.IntegrationTestSupport;

/**
 * US-46, US-47, UC-28, BR-37 (TASK-072): automatic checklist creation on hire &amp; leaving, simple
 * asset return via AssetFacade, skip with reason, blocking close, and RLS isolation.
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
class OnboardingChecklistIntegrationTest extends IntegrationTestSupport {

  private static final AtomicLong SEQ = new AtomicLong(982_000_000_000L);

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JsonMapper json;
  @Autowired private OrganizationFacade organization;
  @MockitoBean private JavaMailSender mail;

  private HrFixture fx;
  private String company;
  private String unit;
  private ApiClient hr;
  private String hrRoleId;
  private String itRoleId;
  private String itEmail;

  @BeforeEach
  void setUp() {
    fx = new HrFixture(port, accounts, passwordEncoder, json, organization);
    String suffix = String.valueOf(SEQ.incrementAndGet());
    company = fx.newCompany("C1" + suffix.substring(suffix.length() - 4));
    unit = fx.newUnit(company, "U" + suffix.substring(suffix.length() - 4), "Phòng Kỹ thuật");
    hr = fx.userWithRole(company, "HR");
    JsonNode rolesResp = fx.read(hr.get("/api/v1/companies/" + company + "/onboarding-assignees"));
    for (JsonNode r : rolesResp.get("roles")) {
      if ("HR".equals(r.get("templateCode").asString(null))) {
        hrRoleId = r.get("id").asString();
      }
    }
    // Create custom "IT" role with ONBOARDING:VIEW so IT staff can complete assigned items
    HttpResponse<String> itRoleResp =
        fx.admin()
            .post(
                "/api/v1/companies/" + company + "/roles",
                fx.write(
                    Map.of(
                        "name",
                        "IT",
                        "scope",
                        "COMPANY",
                        "viewSensitive",
                        false,
                        "permissions",
                        List.of(Map.of("feature", "ONBOARDING", "action", "VIEW")))));
    assertThat(itRoleResp.statusCode()).as(itRoleResp.body()).isEqualTo(201);
    itRoleId = fx.read(itRoleResp).get("id").asString();
    itEmail = fx.accountWithRole(company, "IT");
  }

  @AfterEach
  void tearDown() {
    fx.close();
  }

  @Test
  void createsOnboardingChecklistOnEmployeeCreation() {
    HttpResponse<String> tpl =
        hr.post(
            "/api/v1/companies/" + company + "/onboarding-templates",
            fx.write(
                Map.of(
                    "kind",
                    "ONBOARDING",
                    "name",
                    "Tiếp nhận",
                    "active",
                    true,
                    "isDefault",
                    true,
                    "items",
                    List.of(
                        Map.of(
                            "title",
                            "Cấp laptop",
                            "assigneeKind",
                            "ROLE",
                            "assigneeRoleId",
                            itRoleId,
                            "dueOffsetDays",
                            0)))));
    assertThat(tpl.statusCode()).isEqualTo(201);

    String n = String.valueOf(SEQ.incrementAndGet());
    String empId =
        createEmployee("2027-04-01", "onb." + n + "@hrm.local", n.substring(n.length() - 12));

    JsonNode checklists = fx.read(hr.get("/api/v1/employees/" + empId + "/checklists"));
    assertThat(checklists.size()).isEqualTo(1);
    JsonNode ob = checklists.get(0);
    assertThat(ob.get("kind").asString()).isEqualTo("ONBOARDING");
    assertThat(ob.get("status").asString()).isEqualTo("OPEN");
    assertThat(ob.get("referenceDate").asString()).isEqualTo("2027-04-01");
    assertThat(ob.get("items").size()).isEqualTo(1);
    JsonNode item = ob.get("items").get(0);
    assertThat(item.get("title").asString()).isEqualTo("Cấp laptop");
    assertThat(item.get("dueDate").asString()).isEqualTo("2027-04-01");
    assertThat(item.get("assigneeRoleId").asString()).isEqualTo(itRoleId);
    assertThat(item.get("assigneeName").asString()).isEqualTo("IT");
  }

  @Test
  void createsOffboardingChecklistWithHeldAssets() {
    String empId = fx.newEmployee(company, unit);
    final String assetId = createAndAssignLaptop("LT-001", "Laptop Dell", empId);

    HttpResponse<String> leaving =
        hr.put(
            "/api/v1/employees/" + empId + "/leaving",
            fx.write(Map.of("lastDay", "2027-04-30", "reason", "Nghỉ việc")));
    assertThat(leaving.statusCode()).isEqualTo(204);

    JsonNode checklists = fx.read(hr.get("/api/v1/employees/" + empId + "/checklists"));
    assertThat(checklists.size()).isEqualTo(1);
    JsonNode off = checklists.get(0);
    assertThat(off.get("kind").asString()).isEqualTo("OFFBOARDING");
    assertThat(off.get("status").asString()).isEqualTo("OPEN");
    assertThat(off.get("items").size()).isEqualTo(1);
    JsonNode item = off.get("items").get(0);
    assertThat(item.get("sourceKind").asString()).isEqualTo("ASSET_RETURN");
    assertThat(item.get("assetId").asString()).isEqualTo(assetId);
    assertThat(item.get("assetCode").asString()).isEqualTo("LT-001");
    assertThat(item.get("title").asString()).contains("Thu hồi LT-001");
    assertThat(item.get("dueDate").asString()).isEqualTo("2027-04-30");
  }

  @Test
  void rejectsCloseWhenItemsPending() {
    String empId = fx.newEmployee(company, unit);
    createAndAssignLaptop("LT-001", "Laptop Dell", empId);
    hr.put(
        "/api/v1/employees/" + empId + "/leaving",
        fx.write(Map.of("lastDay", "2027-04-30", "reason", "Nghỉ việc")));
    String checklistId =
        fx.read(hr.get("/api/v1/employees/" + empId + "/checklists")).get(0).get("id").asString();

    HttpResponse<String> closed = hr.post("/api/v1/checklists/" + checklistId + "/close", "{}");
    assertThat(closed.statusCode()).isEqualTo(422);
    assertThat(closed.body()).contains("ONBOARDING_INCOMPLETE_ITEMS");

    JsonNode reloaded = fx.read(hr.get("/api/v1/checklists/" + checklistId));
    assertThat(reloaded.get("status").asString()).isEqualTo("OPEN");
    assertThat(reloaded.get("canClose").asBoolean()).isTrue();
  }

  @Test
  void allowsSkipWithReasonAndClosesChecklist() {
    String empId = fx.newEmployee(company, unit);
    createAndAssignLaptop("LT-001", "Laptop Dell", empId);
    hr.put(
        "/api/v1/employees/" + empId + "/leaving",
        fx.write(Map.of("lastDay", "2027-04-30", "reason", "Nghỉ việc")));
    JsonNode checklist = fx.read(hr.get("/api/v1/employees/" + empId + "/checklists")).get(0);
    String checklistId = checklist.get("id").asString();
    String itemId = checklist.get("items").get(0).get("id").asString();

    HttpResponse<String> badSkip =
        hr.post(
            "/api/v1/checklists/" + checklistId + "/items/" + itemId + "/skip",
            fx.write(Map.of("reason", "   ")));
    assertThat(badSkip.statusCode()).isIn(400, 422);

    HttpResponse<String> skipped =
        hr.post(
            "/api/v1/checklists/" + checklistId + "/items/" + itemId + "/skip",
            fx.write(Map.of("reason", "Mất, đã bồi thường")));
    assertThat(skipped.statusCode()).as(skipped.body()).isEqualTo(200);

    HttpResponse<String> closed = hr.post("/api/v1/checklists/" + checklistId + "/close", "{}");
    assertThat(closed.statusCode()).as(closed.body()).isEqualTo(200);
    JsonNode result = fx.read(closed);
    assertThat(result.get("status").asString()).isEqualTo("CLOSED");
    assertThat(result.get("items").get(0).get("status").asString()).isEqualTo("SKIPPED");
    assertThat(result.get("items").get(0).get("skipReason").asString())
        .isEqualTo("Mất, đã bồi thường");
  }

  @Test
  void completesAssetReturnAndReleasesAsset() {
    String empId = fx.newEmployee(company, unit);
    final String assetId = createAndAssignLaptop("LT-001", "Laptop Dell", empId);
    hr.put(
        "/api/v1/employees/" + empId + "/leaving",
        fx.write(Map.of("lastDay", "2027-04-30", "reason", "Nghỉ việc")));
    JsonNode checklist = fx.read(hr.get("/api/v1/employees/" + empId + "/checklists")).get(0);
    String checklistId = checklist.get("id").asString();
    String itemId = checklist.get("items").get(0).get("id").asString();

    HttpResponse<String> missingCondition =
        hr.post(
            "/api/v1/checklists/" + checklistId + "/items/" + itemId + "/complete",
            fx.write(Map.of("note", "Chưa chọn tình trạng")));
    assertThat(missingCondition.statusCode()).isEqualTo(422);
    assertThat(missingCondition.body()).contains("ONBOARDING_RETURN_CONDITION_REQUIRED");

    HttpResponse<String> completed =
        hr.post(
            "/api/v1/checklists/" + checklistId + "/items/" + itemId + "/complete",
            fx.write(
                Map.of("returnCondition", "GOOD", "date", "2027-04-29", "note", "Đã nhận đủ")));
    assertThat(completed.statusCode()).as(completed.body()).isEqualTo(200);

    JsonNode asset = fx.read(hr.get("/api/v1/assets/" + assetId));
    assertThat(asset.get("status").asString()).isEqualTo("IN_STOCK");
    assertThat(asset.get("holderEmployeeId").isNull()).isTrue();
    JsonNode events = fx.read(hr.get("/api/v1/assets/" + assetId + "/events"));
    assertThat(events.get(0).get("action").asString()).isEqualTo("RETURNED");
    assertThat(events.get(0).get("condition").asString()).isEqualTo("GOOD");

    HttpResponse<String> closed = hr.post("/api/v1/checklists/" + checklistId + "/close", "{}");
    assertThat(closed.statusCode()).isEqualTo(200);
    assertThat(fx.read(closed).get("status").asString()).isEqualTo("CLOSED");
  }

  @Test
  void handlesAlreadyReleasedAssetIdempotently() {
    String emp1 = fx.newEmployee(company, unit);
    String emp2 = fx.newEmployee(company, unit);
    String assetId = createAndAssignLaptop("LT-002", "MacBook", emp1);
    hr.put(
        "/api/v1/employees/" + emp1 + "/leaving",
        fx.write(Map.of("lastDay", "2027-04-30", "reason", "Nghỉ việc")));
    JsonNode checklist = fx.read(hr.get("/api/v1/employees/" + emp1 + "/checklists")).get(0);
    String checklistId = checklist.get("id").asString();
    String itemId = checklist.get("items").get(0).get("id").asString();

    // Return & reassign directly in asset module to emp2
    assertThat(
            hr.post(
                    "/api/v1/assets/" + assetId + "/return",
                    fx.write(Map.of("condition", "GOOD", "date", "2027-04-25", "note", "Trả sớm")))
                .statusCode())
        .isEqualTo(200);
    assertThat(
            hr.post(
                    "/api/v1/assets/" + assetId + "/assignment",
                    fx.write(Map.of("employeeId", emp2, "date", "2027-04-26")))
                .statusCode())
        .isEqualTo(200);

    // Completing item in emp1's checklist must succeed without taking asset from emp2
    HttpResponse<String> completed =
        hr.post(
            "/api/v1/checklists/" + checklistId + "/items/" + itemId + "/complete",
            fx.write(Map.of("returnCondition", "GOOD")));
    assertThat(completed.statusCode()).isEqualTo(200);
    JsonNode asset = fx.read(hr.get("/api/v1/assets/" + assetId));
    assertThat(asset.get("status").asString()).isEqualTo("IN_USE");
    assertThat(asset.get("holderEmployeeId").asString()).isEqualTo(emp2);
  }

  @Test
  void updatesDueDatesOnMoveLeavingAndCancelsOnCancelLeaving() {
    hr.post(
        "/api/v1/companies/" + company + "/onboarding-templates",
        fx.write(
            Map.of(
                "kind",
                "OFFBOARDING",
                "name",
                "Nghỉ việc",
                "active",
                true,
                "isDefault",
                true,
                "items",
                List.of(
                    Map.of(
                        "title",
                        "Khoá tài khoản",
                        "assigneeKind",
                        "ROLE",
                        "assigneeRoleId",
                        itRoleId,
                        "dueOffsetDays",
                        1)))));

    String empId = fx.newEmployee(company, unit);
    hr.put(
        "/api/v1/employees/" + empId + "/leaving",
        fx.write(Map.of("lastDay", "2027-04-30", "reason", "Nghỉ việc")));
    JsonNode first = fx.read(hr.get("/api/v1/employees/" + empId + "/checklists")).get(0);
    String checklistId = first.get("id").asString();
    assertThat(first.get("items").get(0).get("dueDate").asString()).isEqualTo("2027-05-01");

    // Move leaving date -> same checklist updated
    hr.put(
        "/api/v1/employees/" + empId + "/leaving",
        fx.write(Map.of("lastDay", "2027-05-15", "reason", "Gia hạn bàn giao")));
    JsonNode moved = fx.read(hr.get("/api/v1/checklists/" + checklistId));
    assertThat(moved.get("referenceDate").asString()).isEqualTo("2027-05-15");
    assertThat(moved.get("items").get(0).get("dueDate").asString()).isEqualTo("2027-05-16");

    // Cancel leaving -> checklist cancelled
    assertThat(hr.delete("/api/v1/employees/" + empId + "/leaving").statusCode()).isEqualTo(204);
    JsonNode cancelled = fx.read(hr.get("/api/v1/checklists/" + checklistId));
    assertThat(cancelled.get("status").asString()).isEqualTo("CANCELLED");
  }

  @Test
  void enforcesPermissionsAssigneeAndTenantIsolation() {
    hr.post(
        "/api/v1/companies/" + company + "/onboarding-templates",
        fx.write(
            Map.of(
                "kind",
                "ONBOARDING",
                "name",
                "Tiếp nhận",
                "active",
                true,
                "isDefault",
                true,
                "items",
                List.of(
                    Map.of(
                        "title",
                        "Cấp laptop",
                        "assigneeKind",
                        "ROLE",
                        "assigneeRoleId",
                        itRoleId,
                        "dueOffsetDays",
                        0)))));
    String n = String.valueOf(SEQ.incrementAndGet());
    String empId =
        createEmployee("2027-04-01", "emp." + n + "@hrm.local", n.substring(n.length() - 12));
    JsonNode checklist = fx.read(hr.get("/api/v1/employees/" + empId + "/checklists")).get(0);
    String checklistId = checklist.get("id").asString();
    String itemId = checklist.get("items").get(0).get("id").asString();

    // Unauthenticated -> 401
    ApiClient anon = new ApiClient(port);
    assertThat(anon.get("/api/v1/checklists/" + checklistId).statusCode()).isEqualTo(401);

    // Other employee (SELF scope, not assigned) -> 403
    ApiClient otherStaff = fx.userWithRole(company, "Nhân viên");
    assertThat(otherStaff.get("/api/v1/checklists/" + checklistId).statusCode()).isEqualTo(403);
    assertThat(
            otherStaff
                .post("/api/v1/checklists/" + checklistId + "/items/" + itemId + "/complete", "{}")
                .statusCode())
        .isEqualTo(403);

    // IT assignee can view mine, complete assigned item, but cannot skip or close (403)
    ApiClient itUser = fx.login(itEmail);
    JsonNode mine = fx.read(itUser.get("/api/v1/companies/" + company + "/onboarding-items/mine"));
    assertThat(mine.size()).isEqualTo(1);
    assertThat(
            itUser
                .post(
                    "/api/v1/checklists/" + checklistId + "/items/" + itemId + "/skip",
                    fx.write(Map.of("reason", "Không được")))
                .statusCode())
        .isEqualTo(403);
    assertThat(itUser.post("/api/v1/checklists/" + checklistId + "/close", "{}").statusCode())
        .isEqualTo(403);
    assertThat(
            itUser
                .post("/api/v1/checklists/" + checklistId + "/items/" + itemId + "/complete", "{}")
                .statusCode())
        .isEqualTo(200);

    // SELF-scoped ONBOARDING:UPDATE cannot manage another employee's checklist (caller.reaches) ->
    // 403
    assertThat(
            fx.admin()
                .post(
                    "/api/v1/companies/" + company + "/roles",
                    fx.write(
                        Map.of(
                            "name",
                            "SelfMgr",
                            "scope",
                            "SELF",
                            "viewSensitive",
                            false,
                            "permissions",
                            List.of(Map.of("feature", "ONBOARDING", "action", "UPDATE")))))
                .statusCode())
        .isEqualTo(201);
    ApiClient selfMgr = fx.userWithRole(company, "SelfMgr");
    assertThat(selfMgr.post("/api/v1/checklists/" + checklistId + "/close", "{}").statusCode())
        .isEqualTo(403);

    // Cross-company HR -> 404 (RLS)
    String suffixB = String.valueOf(SEQ.incrementAndGet());
    String companyB = fx.newCompany("C2" + suffixB.substring(suffixB.length() - 4));
    ApiClient hrB = fx.userWithRole(companyB, "HR");
    assertThat(hrB.get("/api/v1/checklists/" + checklistId).statusCode()).isEqualTo(404);
  }

  @Test
  void syncsHeldAssetsAndManualItem() {
    String empId = fx.newEmployee(company, unit);
    hr.put(
        "/api/v1/employees/" + empId + "/leaving",
        fx.write(Map.of("lastDay", "2027-04-30", "reason", "Nghỉ việc")));
    // Create asset and assign AFTER leaving was recorded, and add checklist manually / sync
    final String assetId = createAndAssignLaptop("LT-009", "ThinkPad", empId);
    // Since no offboarding template and no assets existed at leaving time, create manual item via
    // template or record leaving again -> triggers offboarding creation
    hr.put(
        "/api/v1/employees/" + empId + "/leaving",
        fx.write(Map.of("lastDay", "2027-05-02", "reason", "Nghỉ việc")));
    JsonNode checklist = fx.read(hr.get("/api/v1/employees/" + empId + "/checklists")).get(0);
    String checklistId = checklist.get("id").asString();
    assertThat(checklist.get("items").size()).isEqualTo(1);

    // Add manual item
    HttpResponse<String> added =
        hr.post(
            "/api/v1/checklists/" + checklistId + "/items",
            fx.write(
                Map.of(
                    "title", "Bàn giao tài liệu dự án",
                    "assigneeKind", "ROLE",
                    "assigneeRoleId", hrRoleId,
                    "dueDate", "2027-05-01")));
    assertThat(added.statusCode()).isEqualTo(201);
    assertThat(fx.read(added).get("items").size()).isEqualTo(2);

    // Assign another laptop and call sync-assets
    createAndAssignLaptop("LT-010", "Screen", empId);
    HttpResponse<String> synced =
        hr.post("/api/v1/checklists/" + checklistId + "/sync-assets", "{}");
    assertThat(synced.statusCode()).isEqualTo(200);
    assertThat(fx.read(synced).get("items").size()).isEqualTo(3);
    assertThat(assetId).isNotBlank();
  }

  private String createEmployee(String hireDate, String email, String nationalId) {
    HttpResponse<String> created =
        hr.post(
            "/api/v1/employees",
            fx.write(
                Map.ofEntries(
                    Map.entry("companyId", company),
                    Map.entry("unitId", unit),
                    Map.entry("fullName", "Nhân viên Mới"),
                    Map.entry("dateOfBirth", "1995-05-10"),
                    Map.entry("gender", "MALE"),
                    Map.entry("nationalId", nationalId),
                    Map.entry("phone", "0912345678"),
                    Map.entry("email", email),
                    Map.entry("hireDate", hireDate),
                    Map.entry("jobTitle", "Kỹ sư"),
                    Map.entry("customValues", Map.of()))));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    return fx.read(created).get("id").asString();
  }

  private String createAndAssignLaptop(String code, String name, String employeeId) {
    String typeId = ensureAssetType("Laptop", "LT");
    HttpResponse<String> created =
        hr.post(
            "/api/v1/assets?companyId=" + company,
            fx.write(Map.of("typeId", typeId, "code", code, "name", name)));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    String assetId = fx.read(created).get("id").asString();
    HttpResponse<String> assigned =
        hr.post(
            "/api/v1/assets/" + assetId + "/assignment",
            fx.write(Map.of("employeeId", employeeId, "date", "2026-01-10")));
    assertThat(assigned.statusCode()).as(assigned.body()).isEqualTo(200);
    return assetId;
  }

  private String ensureAssetType(String name, String prefix) {
    JsonNode existing = fx.read(hr.get("/api/v1/asset-types?companyId=" + company));
    for (JsonNode t : existing) {
      if (prefix.equals(t.get("codePrefix").asString())) {
        return t.get("id").asString();
      }
    }
    HttpResponse<String> created =
        hr.post(
            "/api/v1/asset-types?companyId=" + company,
            fx.write(Map.of("name", name, "codePrefix", prefix)));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    return fx.read(created).get("id").asString();
  }
}
