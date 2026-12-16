package vn.hrmpig.employee;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.employee.internal.service.contract.ContractExpiryService;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.support.ApiClient;
import vn.hrmpig.support.HrFixture;
import vn.hrmpig.support.IntegrationTestSupport;

/** US-07 (TASK-021): labour contracts and expiry reminders over HTTP, PostgreSQL (RLS). */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
@RecordApplicationEvents
class ContractIntegrationTest extends IntegrationTestSupport {

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JsonMapper json;
  @Autowired private OrganizationFacade organization;
  @Autowired private ContractExpiryService expiry;
  @Autowired private ApplicationEvents events;
  @Autowired private Clock clock;
  @MockitoBean private JavaMailSender mail;

  private HrFixture fx;
  private String company;
  private String unit;
  private String employee;
  private ApiClient hr;

  @BeforeEach
  void companyWithEmployee() {
    fx = new HrFixture(port, accounts, passwordEncoder, json, organization);
    company = fx.newCompany("C" + HrFixture.suffix().substring(0, 5));
    unit = fx.newUnit(company, "U" + HrFixture.suffix(), "Phòng");
    employee = fx.newEmployee(company, unit);
    hr = fx.userWithRole(company, "HR");
  }

  @AfterEach
  void close() {
    fx.close();
  }

  @Test
  void rejectsOverlappingContract() {
    assertThat(add(contract("FIXED_TERM", "2026-01-01", "2026-06-30")).statusCode()).isEqualTo(201);

    HttpResponse<String> overlapping = add(contract("FIXED_TERM", "2026-06-15", "2027-06-14"));

    assertThat(overlapping.statusCode()).isEqualTo(409);
    assertThat(overlapping.body()).contains("EMPLOYEE_CONTRACT_OVERLAP");
    assertThat(add(contract("INDEFINITE", "2026-07-01", null)).statusCode()).isEqualTo(201);
    assertThat(list()).hasSize(2);
  }

  @Test
  void fixedTermNeedsEndDate() {
    HttpResponse<String> missing = add(contract("FIXED_TERM", "2026-01-01", null));

    assertThat(missing.statusCode()).isEqualTo(400);
    List<String> fields = new ArrayList<>();
    fx.read(missing).get("errors").forEach(e -> fields.add(e.get("field").asString()));
    assertThat(fields).containsExactly("endDate");
    assertThat(add(contract("INDEFINITE", "2026-01-01", "2026-12-31")).statusCode()).isEqualTo(400);
    assertThat(list()).isEmpty();
  }

  @Test
  void contractNumberIsUniqueInTheCompany() {
    Map<String, Object> first = contract("PROBATION", "2025-01-01", "2025-02-28");
    assertThat(add(first).statusCode()).isEqualTo(201);
    Map<String, Object> second = contract("FIXED_TERM", "2025-03-01", "2026-02-28");
    second.put("number", first.get("number"));

    HttpResponse<String> duplicate = add(second);

    assertThat(duplicate.statusCode()).isEqualTo(409);
    assertThat(duplicate.body()).contains("EMPLOYEE_CONTRACT_NUMBER_EXISTS");
  }

  @Test
  void terminationEndsTheContractAndFreesLaterDays() {
    JsonNode created = fx.read(add(contract("FIXED_TERM", "2026-01-01", "2026-12-31")));
    String id = created.get("id").asString();

    HttpResponse<String> terminated =
        hr.post(
            "/api/v1/contracts/" + id + "/termination",
            fx.write(
                Map.of(
                    "terminatedOn",
                    "2026-03-31",
                    "reason",
                    "Thoả thuận",
                    "version",
                    created.get("version").asLong())));

    assertThat(terminated.statusCode()).as(terminated.body()).isEqualTo(200);
    assertThat(fx.read(terminated).get("status").asString()).isEqualTo("TERMINATED");
    assertThat(add(contract("INDEFINITE", "2026-04-01", null)).statusCode()).isEqualTo(201);
    HttpResponse<String> edit =
        hr.put("/api/v1/contracts/" + id, fx.write(contract("FIXED_TERM", "2026-01-01", null)));
    assertThat(edit.statusCode()).isIn(400, 409);
  }

  @Test
  void updateChangesTheContract() {
    JsonNode created = fx.read(add(contract("PROBATION", "2026-01-01", "2026-02-28")));
    Map<String, Object> body = contract("PROBATION", "2026-01-01", "2026-03-01");
    body.put("number", created.get("number").asString());
    body.put("version", created.get("version").asLong());

    HttpResponse<String> updated =
        hr.put("/api/v1/contracts/" + created.get("id").asString(), fx.write(body));

    assertThat(updated.statusCode()).as(updated.body()).isEqualTo(200);
    assertThat(fx.read(updated).get("endDate").asString()).isEqualTo("2026-03-01");
    HttpResponse<String> stale =
        hr.put("/api/v1/contracts/" + created.get("id").asString(), fx.write(body));
    assertThat(stale.statusCode()).isEqualTo(409);
  }

  @Test
  void noteIsStoredAsCleanedFormattedText() {
    Map<String, Object> body = contract("PROBATION", "2025-01-01", "2025-02-28");
    body.put(
        "note", "<p><strong>Thử việc</strong><img src=x onerror=alert(1)></p><script>x</script>");

    HttpResponse<String> created = add(body);

    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    assertThat(fx.read(created).get("note").asString())
        .isEqualTo("<p><strong>Thử việc</strong></p>");
  }

  @Test
  void noteAllowsLongFormattedText() {
    String filler = "<p><strong>x</strong></p>".repeat(200); // 5000 characters of HTML
    Map<String, Object> ok = contract("PROBATION", "2024-01-01", "2024-02-28");
    ok.put("note", filler);
    Map<String, Object> tooLong = contract("PROBATION", "2024-03-01", "2024-04-28");
    tooLong.put("note", filler + "x");

    assertThat(add(ok).statusCode()).isEqualTo(201);
    assertThat(add(tooLong).statusCode()).isEqualTo(400);
  }

  @Test
  void contractNeedsRightsAndOwnScan() {
    ApiClient plain = fx.userWithRole(company, "Nhân viên");
    assertThat(
            plain
                .post(contractsPath(), fx.write(contract("INDEFINITE", "2026-01-01", null)))
                .statusCode())
        .isEqualTo(403);

    String other = fx.newEmployee(company, unit);
    Map<String, Object> withForeignScan = contract("INDEFINITE", "2026-01-01", null);
    withForeignScan.put("scanDocumentId", documentOf(other));
    HttpResponse<String> foreign = add(withForeignScan);
    assertThat(foreign.statusCode()).isEqualTo(422);
    assertThat(foreign.body()).contains("EMPLOYEE_CONTRACT_SCAN");

    Map<String, Object> withOwnScan = contract("INDEFINITE", "2026-01-01", null);
    String own = documentOf(employee);
    withOwnScan.put("scanDocumentId", own);
    HttpResponse<String> ok = add(withOwnScan);
    assertThat(ok.statusCode()).as(ok.body()).isEqualTo(201);
    assertThat(fx.read(ok).get("scanDocumentId").asString()).isEqualTo(own);

    String otherCompany = fx.newCompany("D" + HrFixture.suffix().substring(0, 5));
    ApiClient strangerHr = fx.userWithRole(otherCompany, "HR");
    assertThat(strangerHr.get(contractsPath()).statusCode()).isIn(403, 404);
  }

  @Test
  void employeeSeesOwnContractsReadOnly() {
    String email = fx.accountWithEmail(HrFixture.email()); // first, so the record links to it
    fx.admin()
        .post(
            "/api/v1/employees",
            fx.write(HrFixture.profile(company, unit, HrFixture.nationalId(), email)));
    String own =
        HrFixture.owner()
            .queryForObject(
                "select id::text from emp_employee where lower(email) = lower(?)",
                String.class,
                email);
    assertThat(
            hr.post(
                    "/api/v1/employees/" + own + "/contracts",
                    fx.write(contract("INDEFINITE", "2026-01-01", null)))
                .statusCode())
        .isEqualTo(201);
    ApiClient self = fx.login(email);

    HttpResponse<String> mine = self.get("/api/v1/employees/me/contracts");

    assertThat(mine.statusCode()).as(mine.body()).isEqualTo(200);
    assertThat(fx.read(mine)).hasSize(1);
    assertThat(fx.read(mine).get(0).get("employeeId").asString()).isEqualTo(own);
    assertThat(self.get(contractsPath()).statusCode()).isIn(403, 404);
  }

  @Test
  void expiringContractIsLabelledAndHrNotified() {
    LocalDate today = LocalDate.now(clock);
    final String hrEmail = fx.accountWithRole(company, "HR");
    JsonNode created =
        fx.read(
            add(
                contract(
                    "FIXED_TERM", today.minusYears(1).toString(), today.plusDays(30).toString())));
    assertThat(created.get("status").asString()).isEqualTo("EXPIRING");
    clearInvocations(mail);

    expiry.scanExpiringContracts(today);

    assertThat(events.stream(ContractExpiring.class))
        .anyMatch(e -> e.contractId().toString().equals(created.get("id").asString()));
    verify(mail, atLeastOnce())
        .send(
            org.mockito.ArgumentMatchers.<SimpleMailMessage>argThat(
                m -> m.getTo() != null && List.of(m.getTo()).contains(hrEmail)));
    JsonNode expiring =
        fx.read(hr.get("/api/v1/contracts/expiring?companyId=" + company + "&days=30"));
    assertThat(expiring).hasSize(1);
    assertThat(expiring.get(0).get("employeeId").asString()).isEqualTo(employee);

    clearInvocations(mail);
    expiry.scanExpiringContracts(today);
    verify(mail, never()).send(any(SimpleMailMessage.class));
  }

  // ---------------------------------------------------------------- helpers

  private String contractsPath() {
    return "/api/v1/employees/" + employee + "/contracts";
  }

  private HttpResponse<String> add(Map<String, Object> body) {
    return hr.post(contractsPath(), fx.write(body));
  }

  private JsonNode list() {
    HttpResponse<String> response = hr.get(contractsPath());
    assertThat(response.statusCode()).isEqualTo(200);
    return fx.read(response);
  }

  private static Map<String, Object> contract(String type, String start, String end) {
    Map<String, Object> c = new LinkedHashMap<>();
    c.put("number", "HD-" + HrFixture.suffix());
    c.put("type", type);
    c.put("startDate", start);
    c.put("endDate", end);
    c.put("note", "Ghi chú");
    return c;
  }

  /** A stored document of {@code employeeId}, inserted directly (storage is not needed here). */
  private String documentOf(String employeeId) {
    String type = UUID.randomUUID().toString();
    HrFixture.owner()
        .update(
            "insert into doc_type (id, group_id, company_id, code, name, created_at, updated_at)"
                + " values (?::uuid, ?, ?::uuid, ?, 'Hợp đồng', now(), now())",
            type,
            organization.groupId(),
            company,
            "HD" + HrFixture.suffix());
    String id = UUID.randomUUID().toString();
    HrFixture.owner()
        .update(
            "insert into doc_file (id, group_id, company_id, employee_id, doc_type_id,"
                + " storage_bucket, storage_key, original_name, content_type, size_bytes,"
                + " uploaded_by, uploaded_at, created_at, updated_at) values (?::uuid, ?,"
                + " ?::uuid, ?::uuid, ?::uuid, 'b', ?, 'hd.pdf', 'application/pdf', 10,"
                + " gen_random_uuid(), now(), now(), now())",
            id,
            organization.groupId(),
            company,
            employeeId,
            type,
            id);
    return id;
  }
}
