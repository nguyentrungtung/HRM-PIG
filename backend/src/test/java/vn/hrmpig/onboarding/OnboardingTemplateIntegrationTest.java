package vn.hrmpig.onboarding;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.LinkedHashMap;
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

/** US-46 (TASK-072): onboarding & offboarding template CRUD, validation, versioning, RLS. */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
class OnboardingTemplateIntegrationTest extends IntegrationTestSupport {

  private static final AtomicLong SEQ = new AtomicLong(981_000_000_000L);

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

  @BeforeEach
  void setUp() {
    fx = new HrFixture(port, accounts, passwordEncoder, json, organization);
    String suffix = String.valueOf(SEQ.incrementAndGet());
    company = fx.newCompany("T1" + suffix.substring(suffix.length() - 4));
    unit = fx.newUnit(company, "U" + suffix.substring(suffix.length() - 4), "Phòng IT");
    hr = fx.userWithRole(company, "HR");
    JsonNode assignees = fx.read(hr.get("/api/v1/companies/" + company + "/onboarding-assignees"));
    for (JsonNode r : assignees.get("roles")) {
      if ("HR".equals(r.get("templateCode").asString(null))) {
        hrRoleId = r.get("id").asString();
        break;
      }
    }
  }

  @AfterEach
  void tearDown() {
    fx.close();
  }

  @Test
  void rejectsItemWithoutAssignee() {
    Map<String, Object> missingKind = new LinkedHashMap<>();
    missingKind.put("title", "Cấp laptop");
    missingKind.put("dueOffsetDays", 0);

    HttpResponse<String> badKind =
        hr.post(
            "/api/v1/companies/" + company + "/onboarding-templates",
            fx.write(
                Map.of(
                    "kind",
                    "ONBOARDING",
                    "name",
                    "Tiếp nhận chuẩn",
                    "active",
                    true,
                    "isDefault",
                    true,
                    "items",
                    List.of(missingKind))));
    assertThat(badKind.statusCode()).isIn(400, 422);

    Map<String, Object> roleNoId = new LinkedHashMap<>();
    roleNoId.put("title", "Cấp laptop");
    roleNoId.put("assigneeKind", "ROLE");
    roleNoId.put("dueOffsetDays", 0);

    HttpResponse<String> badRole =
        hr.post(
            "/api/v1/companies/" + company + "/onboarding-templates",
            fx.write(
                Map.of(
                    "kind",
                    "ONBOARDING",
                    "name",
                    "Tiếp nhận chuẩn",
                    "active",
                    true,
                    "isDefault",
                    true,
                    "items",
                    List.of(roleNoId))));
    assertThat(badRole.statusCode()).isIn(400, 422);
    assertThat(badRole.body()).contains("ONBOARDING_ASSIGNEE_REQUIRED");
  }

  @Test
  void createsUpdatesAndSwitchesDefaultTemplate() {
    String empId = fx.newEmployee(company, unit);
    HttpResponse<String> createdFirst =
        hr.post(
            "/api/v1/companies/" + company + "/onboarding-templates",
            fx.write(
                Map.of(
                    "kind",
                    "ONBOARDING",
                    "name",
                    "Tiếp nhận văn phòng",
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
                            hrRoleId,
                            "dueOffsetDays",
                            0)))));
    assertThat(createdFirst.statusCode()).as(createdFirst.body()).isEqualTo(201);
    JsonNode first = fx.read(createdFirst);
    assertThat(first.get("isDefault").asBoolean()).isTrue();
    assertThat(first.get("items").size()).isEqualTo(1);

    HttpResponse<String> createdSecond =
        hr.post(
            "/api/v1/companies/" + company + "/onboarding-templates",
            fx.write(
                Map.of(
                    "kind",
                    "ONBOARDING",
                    "name",
                    "Tiếp nhận kỹ thuật",
                    "active",
                    true,
                    "isDefault",
                    true,
                    "items",
                    List.of(
                        Map.of(
                            "title",
                            "Tạo tài khoản Git",
                            "assigneeKind",
                            "EMPLOYEE",
                            "assigneeEmployeeId",
                            empId,
                            "dueOffsetDays",
                            1)))));
    assertThat(createdSecond.statusCode()).as(createdSecond.body()).isEqualTo(201);

    JsonNode reloadedFirst =
        fx.read(hr.get("/api/v1/onboarding-templates/" + first.get("id").asString()));
    assertThat(reloadedFirst.get("isDefault").asBoolean()).isFalse();
  }

  @Test
  void validatesBoundariesAndRejectsDuplicateName() {
    HttpResponse<String> created =
        hr.post(
            "/api/v1/companies/" + company + "/onboarding-templates",
            fx.write(
                Map.of(
                    "kind",
                    "OFFBOARDING",
                    "name",
                    "Nghỉ việc chuẩn",
                    "active",
                    true,
                    "isDefault",
                    true,
                    "items",
                    List.of(
                        Map.of(
                            "title",
                            "Khoá email",
                            "assigneeKind",
                            "ROLE",
                            "assigneeRoleId",
                            hrRoleId,
                            "dueOffsetDays",
                            0)))));
    assertThat(created.statusCode()).isEqualTo(201);

    HttpResponse<String> duplicate =
        hr.post(
            "/api/v1/companies/" + company + "/onboarding-templates",
            fx.write(
                Map.of(
                    "kind",
                    "OFFBOARDING",
                    "name",
                    "nghỉ việc chuẩn",
                    "active",
                    true,
                    "isDefault",
                    false,
                    "items",
                    List.of(
                        Map.of(
                            "title",
                            "Khoá VPN",
                            "assigneeKind",
                            "ROLE",
                            "assigneeRoleId",
                            hrRoleId,
                            "dueOffsetDays",
                            0)))));
    assertThat(duplicate.statusCode()).isEqualTo(409);
    assertThat(duplicate.body()).contains("ONBOARDING_TEMPLATE_NAME_EXISTS");

    HttpResponse<String> emptyItems =
        hr.post(
            "/api/v1/companies/" + company + "/onboarding-templates",
            fx.write(
                Map.of(
                    "kind",
                    "OFFBOARDING",
                    "name",
                    "Mẫu rỗng",
                    "active",
                    true,
                    "isDefault",
                    false,
                    "items",
                    List.of())));
    assertThat(emptyItems.statusCode()).isEqualTo(400);

    HttpResponse<String> badOffset =
        hr.post(
            "/api/v1/companies/" + company + "/onboarding-templates",
            fx.write(
                Map.of(
                    "kind",
                    "OFFBOARDING",
                    "name",
                    "Mẫu lệch hạn",
                    "active",
                    true,
                    "isDefault",
                    false,
                    "items",
                    List.of(
                        Map.of(
                            "title",
                            "Quá hạn",
                            "assigneeKind",
                            "ROLE",
                            "assigneeRoleId",
                            hrRoleId,
                            "dueOffsetDays",
                            400)))));
    assertThat(badOffset.statusCode()).isEqualTo(400);
  }

  @Test
  void rejectsStaleTemplateUpdateAndDuplicateResolution() {
    HttpResponse<String> created =
        hr.post(
            "/api/v1/companies/" + company + "/onboarding-templates",
            fx.write(
                Map.of(
                    "kind",
                    "ONBOARDING",
                    "name",
                    "Mẫu v0",
                    "active",
                    true,
                    "isDefault",
                    true,
                    "items",
                    List.of(
                        Map.of(
                            "title",
                            "Ký nội quy",
                            "assigneeKind",
                            "ROLE",
                            "assigneeRoleId",
                            hrRoleId,
                            "dueOffsetDays",
                            0)))));
    JsonNode node = fx.read(created);
    String id = node.get("id").asString();

    HttpResponse<String> updated =
        hr.put(
            "/api/v1/onboarding-templates/" + id,
            fx.write(
                Map.of(
                    "kind",
                    "ONBOARDING",
                    "name",
                    "Mẫu v1",
                    "active",
                    true,
                    "isDefault",
                    true,
                    "version",
                    0,
                    "items",
                    List.of(
                        Map.of(
                            "title",
                            "Ký nội quy mới",
                            "assigneeKind",
                            "ROLE",
                            "assigneeRoleId",
                            hrRoleId,
                            "dueOffsetDays",
                            0)))));
    assertThat(updated.statusCode()).isEqualTo(200);

    HttpResponse<String> stale =
        hr.put(
            "/api/v1/onboarding-templates/" + id,
            fx.write(
                Map.of(
                    "kind",
                    "ONBOARDING",
                    "name",
                    "Mẫu v2",
                    "active",
                    true,
                    "isDefault",
                    true,
                    "version",
                    0,
                    "items",
                    List.of(
                        Map.of(
                            "title",
                            "Ký nội quy 2",
                            "assigneeKind",
                            "ROLE",
                            "assigneeRoleId",
                            hrRoleId,
                            "dueOffsetDays",
                            0)))));
    assertThat(stale.statusCode()).isEqualTo(409);
  }

  @Test
  void enforcesPermissionsAndTenantIsolation() {
    HttpResponse<String> created =
        hr.post(
            "/api/v1/companies/" + company + "/onboarding-templates",
            fx.write(
                Map.of(
                    "kind",
                    "ONBOARDING",
                    "name",
                    "Mẫu công ty A",
                    "active",
                    true,
                    "isDefault",
                    true,
                    "items",
                    List.of(
                        Map.of(
                            "title",
                            "Phát thẻ",
                            "assigneeKind",
                            "ROLE",
                            "assigneeRoleId",
                            hrRoleId,
                            "dueOffsetDays",
                            0)))));
    String templateId = fx.read(created).get("id").asString();

    ApiClient staff = fx.userWithRole(company, "Nhân viên");
    HttpResponse<String> staffCreate =
        staff.post(
            "/api/v1/companies/" + company + "/onboarding-templates",
            fx.write(
                Map.of(
                    "kind",
                    "ONBOARDING",
                    "name",
                    "Mẫu nhân viên",
                    "active",
                    true,
                    "isDefault",
                    false,
                    "items",
                    List.of(
                        Map.of(
                            "title",
                            "Việc",
                            "assigneeKind",
                            "ROLE",
                            "assigneeRoleId",
                            hrRoleId,
                            "dueOffsetDays",
                            0)))));
    assertThat(staffCreate.statusCode()).isEqualTo(403);

    String suffixB = String.valueOf(SEQ.incrementAndGet());
    String companyB = fx.newCompany("T2" + suffixB.substring(suffixB.length() - 4));
    ApiClient hrB = fx.userWithRole(companyB, "HR");

    assertThat(hrB.get("/api/v1/onboarding-templates/" + templateId).statusCode()).isEqualTo(404);
    assertThat(hrB.get("/api/v1/companies/" + company + "/onboarding-templates").statusCode())
        .isIn(403, 404);
  }
}
