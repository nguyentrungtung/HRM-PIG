package vn.hrmpig.identity;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.crypto.password.PasswordEncoder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.identity.internal.entity.Account;
import vn.hrmpig.identity.internal.entity.AccountStatus;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.identity.internal.service.RoleTemplateService;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.support.ApiClient;
import vn.hrmpig.support.IntegrationTestSupport;

/** US-08 (TASK-015) over real HTTP, PostgreSQL (RLS) and Redis. */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false"
    })
class AccessIntegrationTest extends IntegrationTestSupport {

  private static final List<String> USERS_ALL =
      List.of("USERS:VIEW", "USERS:CREATE", "USERS:UPDATE", "USERS:DELETE");

  private static final String PASSWORD =
      "access-test-password"; // test-only fixture, kit:allow-secret

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JsonMapper json;
  @Autowired private OrganizationFacade organization;
  @Autowired private RoleTemplateService templates;

  private ApiClient admin;

  @BeforeEach
  void loginAsSystemAdmin() {
    admin = new ApiClient(port).login(newAccount(true), PASSWORD);
  }

  @AfterEach
  void logout() {
    admin.close();
  }

  @Test
  void everyCompanyGetsTheFourTemplateRoles() {
    String created = newCompany();
    String older = UUID.randomUUID().toString();
    owner()
        .update(
            "insert into org_company (id, group_id, code, name, employee_code_prefix,"
                + " weekly_days_off, approval_reminder_hours, created_at, updated_at, version)"
                + " values (?::uuid, ?, ?, 'Công ty cũ', ?, '{6,7}', 24, now(), now(), 0)",
            older,
            organization.groupId(),
            "OLD" + suffix(),
            "O" + suffix());

    templates.run(null);

    for (String company : List.of(created, older)) {
      JsonNode roles = roles(company);
      assertThat(roles.size()).isEqualTo(4);
      assertThat(names(roles)).containsExactly("HR", "Nhân viên", "Quản lý", "Quản trị");
      for (JsonNode role : roles) {
        boolean sensitive = List.of("ADMIN", "HR").contains(role.get("template").asString());
        assertThat(role.get("viewSensitive").asBoolean()).isEqualTo(sensitive);
      }
    }
  }

  @Test
  void copiedRoleKeepsExactlyTheChosenPermissions() {
    String company = newCompany();
    JsonNode manager = role(roles(company), "Quản lý");
    List<String> permissions = new ArrayList<>();
    for (JsonNode p : manager.get("permissions")) {
      String text = p.get("feature").asString() + ":" + p.get("action").asString();
      if (!text.equals("REQUESTS:APPROVE")) {
        permissions.add(text);
      }
    }

    HttpResponse<String> created =
        admin.post(rolesPath(company), roleBody("Trưởng ca", "UNIT", false, permissions, null));

    assertThat(created.statusCode()).isEqualTo(201);
    JsonNode shift = role(roles(company), "Trưởng ca");
    assertThat(shift.get("scope").asString()).isEqualTo("UNIT");
    assertThat(shift.get("template").isNull()).isTrue();
    assertThat(permissionsOf(shift)).containsExactlyInAnyOrderElementsOf(permissions);
    assertThat(permissionsOf(shift)).doesNotContain("REQUESTS:APPROVE").contains("REQUESTS:VIEW");
  }

  @Test
  void duplicateRoleNameIsRejected() {
    String company = newCompany();
    admin.post(rolesPath(company), roleBody("Trưởng ca", "UNIT", false, List.of(), null));

    HttpResponse<String> duplicate =
        admin.post(rolesPath(company), roleBody("trưởng CA", "COMPANY", false, List.of(), null));

    assertThat(duplicate.statusCode()).isEqualTo(409);
    assertThat(duplicate.body()).contains("IDENTITY_ROLE_NAME_EXISTS");
  }

  @Test
  void staleRoleFormIsRejected() {
    String company = newCompany();
    JsonNode created =
        json.readTree(
            admin
                .post(rolesPath(company), roleBody("Ca đêm", "UNIT", false, List.of(), null))
                .body());
    String path = "/api/v1/roles/" + created.get("id").asString();
    admin.put(path, roleBody("Ca đêm 2", "UNIT", false, List.of(), 0L));

    HttpResponse<String> stale =
        admin.put(path, roleBody("Ca đêm 3", "UNIT", false, List.of(), 0L));

    assertThat(stale.statusCode()).isEqualTo(409);
    assertThat(stale.body()).contains("COMMON_CONFLICT");
  }

  @Test
  void roleInUseCannotBeDeleted() {
    String company = newCompany();
    String roleId =
        json.readTree(
                admin
                    .post(
                        rolesPath(company),
                        roleBody("Trưởng ca", "COMPANY", false, List.of(), null))
                    .body())
            .get("id")
            .asString();
    List<String> holders = new ArrayList<>();
    for (int i = 0; i < 4; i++) {
      String email = newAccount(false);
      holders.add(email);
      assign(email, company, roleId);
    }

    HttpResponse<String> refused = admin.delete("/api/v1/roles/" + roleId);

    assertThat(refused.statusCode()).isEqualTo(409);
    JsonNode body = json.readTree(refused.body());
    assertThat(body.get("code").asString()).isEqualTo("IDENTITY_ROLE_IN_USE");
    List<String> listed = new ArrayList<>();
    body.get("accounts").forEach(a -> listed.add(a.asString()));
    assertThat(listed).containsExactlyInAnyOrderElementsOf(holders);
    assertThat(names(roles(company))).contains("Trưởng ca");
  }

  @Test
  void unusedRoleIsDeleted() {
    String company = newCompany();
    String roleId =
        json.readTree(
                admin
                    .post(rolesPath(company), roleBody("Tạm", "SELF", false, List.of(), null))
                    .body())
            .get("id")
            .asString();

    assertThat(admin.delete("/api/v1/roles/" + roleId).statusCode()).isEqualTo(204);
    assertThat(names(roles(company))).doesNotContain("Tạm");
  }

  @Test
  void usersWithoutUserAdminPermissionAreForbidden() {
    String company = newCompany();
    try (ApiClient employee = new ApiClient(port).login(newAccount(false), PASSWORD)) {
      assertThat(employee.get(rolesPath(company)).statusCode()).isEqualTo(403);
      assertThat(
              employee
                  .post(rolesPath(company), roleBody("X", "SELF", false, List.of(), null))
                  .statusCode())
          .isEqualTo(403);
    }
  }

  @Test
  void meListsRightsPerCompany() {
    String first = newCompany();
    String second = newCompany();
    String user = newAccount(false);
    assign(user, first, newRole(first, "Xem NS", "COMPANY", List.of("EMPLOYEES:VIEW")));
    assign(user, second, newRole(second, "Xem CC", "COMPANY", List.of("ORGANIZATION:VIEW")));

    try (ApiClient u = new ApiClient(port).login(user, PASSWORD)) {
      JsonNode me = json.readTree(u.get("/api/v1/auth/me").body());

      Map<String, String> rights = new HashMap<>();
      me.get("companies")
          .forEach(c -> rights.put(c.get("companyId").asString(), c.get("permissions").toString()));
      assertThat(rights)
          .containsOnly(
              Map.entry(first, "[\"EMPLOYEES:VIEW\"]"),
              Map.entry(second, "[\"ORGANIZATION:VIEW\"]"));
    }
  }

  @Test
  void unitScopeCoversTheUnitAndItsChildrenOnly() {
    String company = newCompany();
    String other = newCompany();
    String sales = newUnit(company, "Kinh doanh", null);
    String salesNorth = newUnit(company, "KD Miền Bắc", sales);
    newUnit(company, "Kế toán", null);
    String lead = newRole(company, "Trưởng KD", "UNIT", List.of("EMPLOYEES:VIEW"));
    String user = newAccount(false);
    assign(user, company, lead, sales);

    try (ApiClient u = new ApiClient(port).login(user, PASSWORD)) {
      JsonNode me = json.readTree(u.get("/api/v1/auth/me").body());

      assertThat(me.get("permissions").toString()).isEqualTo("[\"EMPLOYEES:VIEW\"]");
      assertThat(me.get("companies").size()).isEqualTo(1);
      assertThat(me.get("companies").get(0).get("companyId").asString()).isEqualTo(company);
      assertThat(me.get("companies").get(0).get("permissions").toString())
          .isEqualTo("[\"EMPLOYEES:VIEW\"]");
      JsonNode scope = me.get("scope");
      assertThat(scope.get("wholeGroup").asBoolean()).isFalse();
      assertThat(scope.get("companies").has(company)).isTrue();
      assertThat(scope.get("companies").has(other)).isFalse();
      JsonNode reach = scope.get("companies").get(company);
      assertThat(reach.get("wholeCompany").asBoolean()).isFalse();
      List<String> units = new ArrayList<>();
      reach.get("unitIds").forEach(id -> units.add(id.asString()));
      assertThat(units).containsExactlyInAnyOrder(sales, salesNorth);
    }
  }

  @Test
  void nonAdminCannotGrantMoreThanTheyHave() {
    String company = newCompany();
    String other = newCompany();
    String userAdmin =
        newRole(
            company,
            "Quản lý người dùng",
            "COMPANY",
            List.of(
                "USERS:VIEW", "USERS:CREATE", "USERS:UPDATE", "USERS:DELETE", "EMPLOYEES:VIEW"));
    String hr = newAccount(false);
    assign(hr, company, userAdmin);

    try (ApiClient client = new ApiClient(port).login(hr, PASSWORD)) {
      HttpResponse<String> payroll =
          client.post(
              rolesPath(company),
              roleBody("Lương", "COMPANY", false, List.of("PAYROLL:VIEW"), null));
      HttpResponse<String> group =
          client.post(rolesPath(company), roleBody("Tập đoàn", "GROUP", false, List.of(), null));
      HttpResponse<String> sensitive =
          client.post(rolesPath(company), roleBody("Nhạy cảm", "COMPANY", true, List.of(), null));
      HttpResponse<String> allowed =
          client.post(
              rolesPath(company),
              roleBody("Xem nhân sự", "UNIT", false, List.of("EMPLOYEES:VIEW"), null));

      assertThat(payroll.statusCode()).isEqualTo(403);
      assertThat(payroll.body()).contains("IDENTITY_PRIVILEGE_ESCALATION");
      assertThat(group.statusCode()).isEqualTo(403);
      assertThat(sensitive.statusCode()).isEqualTo(403);
      assertThat(allowed.statusCode()).isEqualTo(201);
      assertThat(client.get(rolesPath(other)).statusCode()).isEqualTo(404);
    }
  }

  @Test
  void userAdminRightsStayInTheirCompany() {
    String company = newCompany();
    String other = newCompany();
    String userAdmin = newRole(company, "QL người dùng", "COMPANY", USERS_ALL);
    String employeeOther = roleId(other, "Nhân viên");
    String hr = newAccount(false);
    assign(hr, company, userAdmin);
    assign(hr, other, employeeOther);

    try (ApiClient client = new ApiClient(port).login(hr, PASSWORD)) {
      assertThat(client.get(rolesPath(company)).statusCode()).isEqualTo(200);
      assertThat(client.get(rolesPath(other)).statusCode()).isEqualTo(403);
      assertThat(
              client
                  .post(rolesPath(other), roleBody("Chéo", "SELF", false, List.of(), null))
                  .statusCode())
          .isEqualTo(403);
      assertThat(
              client
                  .post(
                      "/api/v1/companies/" + other + "/accounts",
                      accountBody("c-" + suffix() + "@x.vn", employeeOther))
                  .statusCode())
          .isEqualTo(403);
    }
  }

  @Test
  void unitScopedUserAdminCannotWidenScope() {
    String company = newCompany();
    String sales = newUnit(company, "Kinh doanh", null);
    final String salesNorth = newUnit(company, "KD Miền Bắc", sales);
    final String accounting = newUnit(company, "Kế toán", null);
    List<String> leadPermissions = new ArrayList<>(USERS_ALL);
    leadPermissions.add("EMPLOYEES:VIEW");
    String lead = newRole(company, "QL KD", "UNIT", leadPermissions);
    String unitRole = newRole(company, "NV KD", "UNIT", List.of("EMPLOYEES:VIEW"));
    String companyRole = newRole(company, "Toàn công ty", "COMPANY", List.of("EMPLOYEES:VIEW"));
    String hr = newAccount(false);
    assign(hr, company, lead, sales);
    String wide = newAccount(false);
    assign(wide, company, companyRole);

    try (ApiClient client = new ApiClient(port).login(hr, PASSWORD)) {
      assertThat(
              client
                  .post(rolesPath(company), roleBody("Rộng", "COMPANY", false, List.of(), null))
                  .statusCode())
          .isEqualTo(403);
      assertThat(
              client
                  .put(
                      "/api/v1/roles/" + lead,
                      roleBody("QL KD", "COMPANY", false, leadPermissions, 0L))
                  .statusCode())
          .isEqualTo(403);
      String companyAccounts = "/api/v1/companies/" + company + "/accounts";
      assertThat(
              client
                  .post(companyAccounts, accountBody("w-" + suffix() + "@x.vn", companyRole))
                  .statusCode())
          .isEqualTo(403);
      assertThat(
              client
                  .post(
                      companyAccounts, accountBody("a-" + suffix() + "@x.vn", unitRole, accounting))
                  .statusCode())
          .isEqualTo(403);
      assertThat(
              client
                  .post(
                      companyAccounts, accountBody("n-" + suffix() + "@x.vn", unitRole, salesNorth))
                  .statusCode())
          .isEqualTo(201);
      assertThat(
              client
                  .put(
                      "/api/v1/accounts/" + accountId(hr) + "/companies/" + company + "/role",
                      "{\"roleId\":\"%s\"}".formatted(companyRole))
                  .statusCode())
          .isEqualTo(403);
      assertThat(client.post("/api/v1/accounts/" + accountId(wide) + "/lock", "{}").statusCode())
          .isEqualTo(403);
    }
  }

  @Test
  void rolesOfAnotherCompanyAreInvisible() throws SQLException {
    String first = newCompany();
    String second = newCompany();

    try (Connection app =
        DriverManager.getConnection(POSTGRES.getJdbcUrl(), "hrm_app", APP_DB_PASSWORD)) {
      try (PreparedStatement context =
          app.prepareStatement(
              "select set_config('app.group_id', ?, false), set_config('app.company_ids', ?,"
                  + " false), set_config('app.all_companies', 'false', false)")) {
        context.setString(1, organization.groupId().toString());
        context.setString(2, first);
        context.execute();
      }
      assertThat(count(app, "select count(*) from iam_role where company_id = '" + first + "'"))
          .isEqualTo(4);
      assertThat(count(app, "select count(*) from iam_role where company_id = '" + second + "'"))
          .isZero();
      int ownPermissions =
          owner()
              .queryForObject(
                  "select count(*) from iam_role_permission p join iam_role r on r.id = p.role_id"
                      + " where r.company_id = ?::uuid",
                  Integer.class,
                  first);
      assertThat(count(app, "select count(*) from iam_role_permission")).isEqualTo(ownPermissions);
    }
  }

  @Test
  void recordsAuditLogsOnRoleAndAccountChanges() {
    String company = newCompany();
    String roleId = newRole(company, "Kiểm toán", "COMPANY", List.of("AUDIT_LOGS:VIEW"));
    assertThat(
            owner()
                .queryForObject(
                    "select action from audit_log where entity_type = 'ROLE' and entity_id ="
                        + " ?::uuid",
                    String.class,
                    roleId))
        .isEqualTo("CREATE");

    HttpResponse<String> updated =
        admin.put(
            "/api/v1/roles/" + roleId,
            roleBody("Kiểm toán nội bộ", "COMPANY", false, List.of("AUDIT_LOGS:VIEW"), 0L));
    assertThat(updated.statusCode()).isEqualTo(200);
    assertThat(
            owner()
                .queryForList(
                    "select action from audit_log where entity_type = 'ROLE' and entity_id ="
                        + " ?::uuid order by occurred_at",
                    String.class,
                    roleId))
        .containsExactly("CREATE", "UPDATE");

    String targetEmail = newAccount(false);
    String targetId = accountId(targetEmail);
    String hrRoleId = roleId(company, "HR");
    assertThat(
            admin
                .put(
                    "/api/v1/accounts/" + targetId + "/companies/" + company + "/role",
                    "{\"roleId\":\"" + hrRoleId + "\"}")
                .statusCode())
        .isEqualTo(200);
    assertThat(admin.post("/api/v1/accounts/" + targetId + "/lock", "").statusCode())
        .isEqualTo(204);
    assertThat(admin.post("/api/v1/accounts/" + targetId + "/sessions/revoke", "").statusCode())
        .isEqualTo(204);
    assertThat(admin.post("/api/v1/accounts/" + targetId + "/unlock", "").statusCode())
        .isEqualTo(204);

    assertThat(
            owner()
                .queryForList(
                    "select action || ':' || array_to_string(fields, ',')"
                        + " from audit_log where entity_type = 'ACCOUNT' and entity_id = ?::uuid"
                        + " order by occurred_at",
                    String.class,
                    targetId))
        .containsExactly("UPDATE:roleId", "UPDATE:status", "DELETE:sessions", "UPDATE:status");

    assertThat(admin.delete("/api/v1/roles/" + roleId).statusCode()).isEqualTo(204);
    assertThat(
            owner()
                .queryForList(
                    "select action from audit_log where entity_type = 'ROLE' and entity_id ="
                        + " ?::uuid order by occurred_at",
                    String.class,
                    roleId))
        .containsExactly("CREATE", "UPDATE", "DELETE");
  }

  @Test
  void employeeTemplateStartsWithSelfServiceRightsOnly() {
    String company = newCompany();
    JsonNode employeeRole = role(roles(company), "Nhân viên");
    assertThat(employeeRole.get("scope").asString()).isEqualTo("SELF");
    assertThat(employeeRole.get("viewSensitive").asBoolean()).isFalse();
    assertThat(permissionsOf(employeeRole))
        .containsExactlyInAnyOrder(
            "REQUESTS:VIEW",
            "REQUESTS:CREATE",
            "ANNOUNCEMENTS:VIEW",
            "ORGANIZATION:VIEW",
            "ADVANCES:VIEW",
            "ADVANCES:CREATE",
            "CALENDAR:VIEW");

    String email = newAccount(false);
    assign(email, company, employeeRole.get("id").asString());
    try (ApiClient staff = new ApiClient(port).login(email, PASSWORD)) {
      JsonNode me = json.readTree(staff.get("/api/v1/auth/me").body());
      assertThat(permissionsOfCompany(me, company))
          .containsExactlyInAnyOrder(
              "REQUESTS:VIEW",
              "REQUESTS:CREATE",
              "ANNOUNCEMENTS:VIEW",
              "ORGANIZATION:VIEW",
              "ADVANCES:VIEW",
              "ADVANCES:CREATE",
              "CALENDAR:VIEW");
      assertThat(staff.get("/api/v1/contracts/expiring?companyId=" + company).statusCode())
          .isEqualTo(403);
      assertThat(staff.get("/api/v1/companies/" + company + "/shifts").statusCode()).isEqualTo(403);
      assertThat(staff.get("/api/v1/companies/" + company + "/attendance-imports").statusCode())
          .isEqualTo(403);
      assertThat(staff.get("/api/v1/companies/" + company + "/leave-balances").statusCode())
          .isEqualTo(403);
      assertThat(staff.get("/api/v1/documents/expiring?companyId=" + company).statusCode())
          .isEqualTo(403);
      assertThat(staff.get("/api/v1/companies/" + company + "/checklists").statusCode())
          .isEqualTo(403);
      assertThat(
              staff.get("/api/v1/companies/" + company + "/correspondence/registers").statusCode())
          .isEqualTo(403);
      assertThat(
              staff.get("/api/v1/companies/" + company + "/correspondence/incoming").statusCode())
          .isEqualTo(403);
      assertThat(
              staff.get("/api/v1/companies/" + company + "/correspondence/outgoing").statusCode())
          .isEqualTo(403);
      // Self-service endpoints still work without HR/admin permissions
      assertThat(staff.get("/api/v1/document-folders?companyId=" + company).statusCode())
          .isEqualTo(200);
      assertThat(staff.get("/api/v1/companies/" + company + "/announcements").statusCode())
          .isEqualTo(200);
      assertThat(staff.get("/api/v1/companies/" + company + "/advances").statusCode())
          .isEqualTo(200);
    }
  }

  @Test
  void adminCanDynamicallyGrantAndRevokePermissionsOnAnyRoleAndAccount() {
    String company = newCompany();
    JsonNode employeeRole = role(roles(company), "Nhân viên");
    String empRoleId = employeeRole.get("id").asString();
    String hrRoleId = roleId(company, "HR");
    String email = newAccount(false);
    String empAccountId = accountId(email);
    assign(email, company, empRoleId);

    try (ApiClient staff = new ApiClient(port).login(email, PASSWORD)) {
      // 1. Admin grants extra permissions onto the SELF-scoped Nhân viên role -> effective at once
      List<String> expanded =
          List.of(
              "REQUESTS:VIEW",
              "REQUESTS:CREATE",
              "ADVANCES:VIEW",
              "CALENDAR:VIEW",
              "EMPLOYEES:VIEW",
              "ATTENDANCE:VIEW",
              "DOCUMENTS:VIEW",
              "ONBOARDING:VIEW",
              "CORRESPONDENCE:VIEW");
      HttpResponse<String> granted =
          admin.put(
              "/api/v1/roles/" + empRoleId, roleBody("Nhân viên", "SELF", false, expanded, 0L));
      assertThat(granted.statusCode()).as(granted.body()).isEqualTo(200);

      JsonNode meExpanded = json.readTree(staff.get("/api/v1/auth/me").body());
      assertThat(permissionsOfCompany(meExpanded, company))
          .containsExactlyInAnyOrderElementsOf(expanded);
      assertThat(staff.get("/api/v1/contracts/expiring?companyId=" + company).statusCode())
          .isEqualTo(200);
      assertThat(staff.get("/api/v1/companies/" + company + "/shifts").statusCode()).isEqualTo(200);
      assertThat(staff.get("/api/v1/companies/" + company + "/attendance-imports").statusCode())
          .isEqualTo(200);
      assertThat(staff.get("/api/v1/documents/expiring?companyId=" + company).statusCode())
          .isEqualTo(200);
      assertThat(staff.get("/api/v1/companies/" + company + "/checklists").statusCode())
          .isEqualTo(200);
      assertThat(
              staff.get("/api/v1/companies/" + company + "/correspondence/registers").statusCode())
          .isEqualTo(200);
      assertThat(
              staff.get("/api/v1/companies/" + company + "/correspondence/incoming").statusCode())
          .isEqualTo(200);
      assertThat(
              staff.get("/api/v1/companies/" + company + "/correspondence/outgoing").statusCode())
          .isEqualTo(200);

      // 2. Admin clears ALL permissions ([]) on that role -> immediately revoked on live session
      long nextVersion = json.readTree(granted.body()).get("version").asLong();
      assertThat(nextVersion).isEqualTo(1L);
      HttpResponse<String> cleared =
          admin.put(
              "/api/v1/roles/" + empRoleId,
              roleBody("Nhân viên", "SELF", false, List.of(), nextVersion));
      assertThat(cleared.statusCode()).as(cleared.body()).isEqualTo(200);

      JsonNode meCleared = json.readTree(staff.get("/api/v1/auth/me").body());
      assertThat(permissionsOfCompany(meCleared, company)).isEmpty();
      assertThat(staff.get("/api/v1/companies/" + company + "/shifts").statusCode()).isEqualTo(403);
      assertThat(staff.get("/api/v1/companies/" + company + "/advances").statusCode())
          .isEqualTo(403);

      // 3. Admin switches account to HR, removes role completely, then re-assigns HR cleanly
      String accountRolePath =
          "/api/v1/accounts/" + empAccountId + "/companies/" + company + "/role";
      assertThat(admin.put(accountRolePath, "{\"roleId\":\"%s\"}".formatted(hrRoleId)).statusCode())
          .isEqualTo(200);
      assertThat(staff.get("/api/v1/companies/" + company + "/shifts").statusCode()).isEqualTo(200);

      assertThat(admin.delete(accountRolePath).statusCode()).isEqualTo(204);
      assertThat(staff.get("/api/v1/companies/" + company + "/shifts").statusCode()).isEqualTo(403);

      assertThat(admin.put(accountRolePath, "{\"roleId\":\"%s\"}".formatted(hrRoleId)).statusCode())
          .isEqualTo(200);
      assertThat(staff.get("/api/v1/companies/" + company + "/shifts").statusCode()).isEqualTo(200);
    }
  }

  @Test
  void employeeTemplateTrimMigrationPreservesCustomizedRoles() throws IOException {
    String companyUnedited = newCompany();
    String companyCustom = newCompany();
    String uneditedId = roleId(companyUnedited, "Nhân viên");
    String customId = roleId(companyCustom, "Nhân viên");

    // Simulate legacy seeded role (version = 0) vs role customized via API (version > 0)
    List<String> legacyExtra =
        List.of(
            "EMPLOYEES:VIEW",
            "ATTENDANCE:VIEW",
            "ATTENDANCE:CREATE",
            "DOCUMENTS:VIEW",
            "ONBOARDING:VIEW",
            "CORRESPONDENCE:VIEW",
            "CORRESPONDENCE:CREATE");
    JdbcTemplate jdbc = owner();
    for (String perm : legacyExtra) {
      String[] parts = perm.split(":");
      jdbc.update(
          "insert into iam_role_permission (role_id, feature, action) values (?::uuid, ?, ?)"
              + " on conflict do nothing",
          uneditedId,
          parts[0],
          parts[1]);
    }
    List<String> customPerms =
        new ArrayList<>(permissionsOf(role(roles(companyCustom), "Nhân viên")));
    customPerms.addAll(legacyExtra);
    HttpResponse<String> customized =
        admin.put(
            "/api/v1/roles/" + customId, roleBody("Nhân viên", "SELF", false, customPerms, 0L));
    assertThat(customized.statusCode()).as(customized.body()).isEqualTo(200);
    assertThat(json.readTree(customized.body()).get("version").asLong()).isGreaterThan(0L);

    String migrationSql =
        new ClassPathResource(
                "db/migration/V202612181000__trim_employee_template_default_permissions.sql")
            .getContentAsString(StandardCharsets.UTF_8);
    // Execute twice to verify idempotency and optimistic-lock version bump on trimmed rows
    jdbc.execute(migrationSql);
    jdbc.execute(migrationSql);

    JsonNode trimmed = role(roles(companyUnedited), "Nhân viên");
    assertThat(trimmed.get("version").asLong()).isEqualTo(1L);
    assertThat(permissionsOf(trimmed))
        .containsExactlyInAnyOrder(
            "REQUESTS:VIEW",
            "REQUESTS:CREATE",
            "ANNOUNCEMENTS:VIEW",
            "ORGANIZATION:VIEW",
            "ADVANCES:VIEW",
            "ADVANCES:CREATE",
            "CALENDAR:VIEW");
    assertThat(permissionsOf(role(roles(companyCustom), "Nhân viên"))).containsAll(legacyExtra);
  }

  private static List<String> permissionsOfCompany(JsonNode me, String companyId) {
    List<String> result = new ArrayList<>();
    for (JsonNode entry : me.get("companies")) {
      if (companyId.equals(entry.get("companyId").asString())) {
        entry.get("permissions").forEach(p -> result.add(p.asString()));
      }
    }
    return result;
  }

  private static int count(Connection app, String sql) throws SQLException {
    try (PreparedStatement query = app.prepareStatement(sql);
        ResultSet rows = query.executeQuery()) {
      rows.next();
      return rows.getInt(1);
    }
  }

  private void assign(String email, String company, String roleId) {
    assign(email, company, roleId, null);
  }

  private void assign(String email, String company, String roleId, String unitId) {
    owner()
        .update(
            "insert into iam_role_assignment (id, group_id, company_id, account_id, role_id,"
                + " unit_id, created_at, updated_at, version) select ?::uuid, ?, ?::uuid, a.id,"
                + " ?::uuid, ?::uuid, now(), now(), 0 from iam_account a where a.email = ?",
            UUID.randomUUID().toString(),
            organization.groupId(),
            company,
            roleId,
            unitId,
            email);
  }

  private String newUnit(String company, String name, String parentId) {
    String parent = parentId == null ? "null" : "\"" + parentId + "\"";
    HttpResponse<String> created =
        admin.post(
            "/api/v1/companies/" + company + "/units",
            "{\"code\":\"%s\",\"name\":\"%s\",\"type\":\"DEPARTMENT\",\"parentId\":%s}"
                .formatted(suffix(), name, parent));
    assertThat(created.statusCode()).isEqualTo(201);
    return json.readTree(created.body()).get("id").asString();
  }

  private String newRole(String company, String name, String scope, List<String> permissions) {
    HttpResponse<String> created =
        admin.post(rolesPath(company), roleBody(name, scope, false, permissions, null));
    assertThat(created.statusCode()).isEqualTo(201);
    return json.readTree(created.body()).get("id").asString();
  }

  private String newAccount(boolean systemAdmin) {
    String email = "access-" + UUID.randomUUID() + "@example.com";
    Account account = new Account(email, passwordEncoder.encode(PASSWORD), AccountStatus.ACTIVE);
    if (systemAdmin) {
      account.grantSystemAdmin();
    }
    accounts.save(account);
    return email;
  }

  private String newCompany() {
    String code = suffix();
    HttpResponse<String> created =
        admin.post(
            "/api/v1/companies",
            "{\"code\":\"%s\",\"name\":\"Công ty %s\",\"employeeCodePrefix\":\"%s\"}"
                .formatted(code, code, code));
    assertThat(created.statusCode()).isEqualTo(201);
    return json.readTree(created.body()).get("id").asString();
  }

  private String roleId(String company, String name) {
    for (JsonNode role : roles(company)) {
      if (role.get("name").asString().equals(name)) {
        return role.get("id").asString();
      }
    }
    throw new AssertionError("no role " + name);
  }

  private static String accountId(String email) {
    return owner()
        .queryForObject("select id::text from iam_account where email = ?", String.class, email);
  }

  private static String accountBody(String email, String roleId) {
    return "{\"email\":\"%s\",\"roleId\":\"%s\"}".formatted(email, roleId);
  }

  private static String accountBody(String email, String roleId, String unitId) {
    return "{\"email\":\"%s\",\"roleId\":\"%s\",\"unitId\":\"%s\"}"
        .formatted(email, roleId, unitId);
  }

  private JsonNode roles(String company) {
    HttpResponse<String> response = admin.get(rolesPath(company));
    assertThat(response.statusCode()).isEqualTo(200);
    return json.readTree(response.body());
  }

  private static JsonNode role(JsonNode roles, String name) {
    for (JsonNode role : roles) {
      if (role.get("name").asString().equals(name)) {
        return role;
      }
    }
    throw new AssertionError("no role " + name);
  }

  private static List<String> names(JsonNode roles) {
    List<String> names = new ArrayList<>();
    roles.forEach(r -> names.add(r.get("name").asString()));
    return names;
  }

  private static List<String> permissionsOf(JsonNode role) {
    List<String> permissions = new ArrayList<>();
    role.get("permissions")
        .forEach(
            p -> permissions.add(p.get("feature").asString() + ":" + p.get("action").asString()));
    return permissions;
  }

  static String roleBody(
      String name, String scope, boolean sensitive, List<String> permissions, Long version) {
    StringBuilder items = new StringBuilder();
    for (String permission : permissions) {
      String[] parts = permission.split(":");
      if (!items.isEmpty()) {
        items.append(',');
      }
      items.append("{\"feature\":\"%s\",\"action\":\"%s\"}".formatted(parts[0], parts[1]));
    }
    return "{\"name\":\"%s\",\"scope\":\"%s\",\"viewSensitive\":%s,\"permissions\":[%s]%s}"
        .formatted(name, scope, sensitive, items, version == null ? "" : ",\"version\":" + version);
  }

  static String rolesPath(String company) {
    return "/api/v1/companies/" + company + "/roles";
  }

  static String suffix() {
    return UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
  }

  private static JdbcTemplate owner() {
    return new JdbcTemplate(
        new DriverManagerDataSource(
            POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
  }
}
