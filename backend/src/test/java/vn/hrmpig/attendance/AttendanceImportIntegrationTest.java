package vn.hrmpig.attendance;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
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
import vn.hrmpig.attendance.internal.service.punch.WiseEyeWorkbook;
import vn.hrmpig.identity.internal.entity.Account;
import vn.hrmpig.identity.internal.entity.AccountStatus;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.support.ApiClient;
import vn.hrmpig.support.ExcelSecurityFixtures;
import vn.hrmpig.support.IntegrationTestSupport;

/** US-21 (TASK-034): timekeeper column mappings, 3000-row XLSX/CSV import, errors, and dedupe. */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
class AttendanceImportIntegrationTest extends IntegrationTestSupport {

  private static final String PASSWORD = "att-imp-password-123"; // kit:allow-secret
  private static final AtomicLong SEQ = new AtomicLong(965_000_000_000L);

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
    admin = login(createAccount(true));
  }

  @AfterEach
  void tearDown() {
    clients.forEach(ApiClient::close);
    clients.clear();
  }

  @Test
  void imports3000ValidRowsFromXlsxAndSkipsDuplicatesOnReimport() throws Exception {
    UUID companyId = createCompany("ATI1");
    UUID unitId = createUnit(companyId, "Nhà máy");
    List<String> codes = new ArrayList<>();
    for (int i = 0; i < 30; i++) {
      String attCode = "MCC-" + String.format("%03d", i + 1);
      String email = "imp-" + i + "-" + UUID.randomUUID() + "@hrm.local";
      createEmployee(companyId, unitId, email, attCode);
      codes.add(attCode);
    }

    HttpResponse<String> mapRes =
        admin.post(
            "/api/v1/companies/" + companyId + "/attendance-import-mappings",
            json.writeValueAsString(
                Map.of(
                    "name", "Máy ZKTeco",
                    "attendanceCodeColumn", "Mã CC",
                    "timeMode", "SINGLE",
                    "datetimeColumn", "Thời gian",
                    "datetimeFormat", "yyyy-MM-dd HH:mm:ss",
                    "headerRow", 1)));
    assertThat(mapRes.statusCode()).isEqualTo(201);
    UUID mappingId = UUID.fromString(json.readTree(mapRes.body()).get("id").asString());

    byte[] xlsx = buildXlsx3000(codes);
    HttpResponse<String> import1 =
        admin.postMultipart(
            "/api/v1/companies/" + companyId + "/attendance-imports?mappingId=" + mappingId,
            "file",
            "punches.xlsx",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            xlsx);
    assertThat(import1.statusCode()).isEqualTo(200);
    JsonNode r1 = json.readTree(import1.body());
    assertThat(r1.get("totalRows").asInt()).isEqualTo(3000);
    assertThat(r1.get("insertedCount").asInt()).isEqualTo(3000);
    assertThat(r1.get("skippedDuplicates").asInt()).isZero();
    assertThat(r1.get("errorCount").asInt()).isZero();

    // AC6: re-import same file -> 0 inserted, 3000 skippedDuplicates
    HttpResponse<String> import2 =
        admin.postMultipart(
            "/api/v1/companies/" + companyId + "/attendance-imports?mappingId=" + mappingId,
            "file",
            "punches.xlsx",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            xlsx);
    assertThat(import2.statusCode()).isEqualTo(200);
    JsonNode r2 = json.readTree(import2.body());
    assertThat(r2.get("insertedCount").asInt()).isZero();
    assertThat(r2.get("skippedDuplicates").asInt()).isEqualTo(3000);
  }

  @Test
  void recordsValidRowsFromCsvWithFallbackCodeAndReturns10UnmatchedErrors() throws Exception {
    UUID companyId = createCompany("ATI2");
    UUID unitId = createUnit(companyId, "Văn phòng");
    // Employee without attendance_code -> fallback matches emp_employee.code
    String empCode =
        createEmployeeAndReturnCode(
            companyId, unitId, "csv-" + UUID.randomUUID() + "@hrm.local", null);

    HttpResponse<String> mapRes =
        admin.post(
            "/api/v1/companies/" + companyId + "/attendance-import-mappings",
            json.writeValueAsString(
                Map.of(
                    "name", "CSV 2 cột",
                    "attendanceCodeColumn", "MaCC",
                    "timeMode", "SPLIT",
                    "dateColumn", "Ngay",
                    "timeColumn", "Gio",
                    "dateFormat", "dd/MM/yyyy",
                    "timeFormat", "HH:mm",
                    "headerRow", 1)));
    assertThat(mapRes.statusCode()).isEqualTo(201);
    UUID mappingId = UUID.fromString(json.readTree(mapRes.body()).get("id").asString());

    StringBuilder csv = new StringBuilder("MaCC,Ngay,Gio\n");
    for (int i = 0; i < 5; i++) {
      csv.append(empCode).append(",0").append(i + 1).append("/12/2026,08:00\n");
    }
    for (int i = 0; i < 10; i++) {
      csv.append("UNKNOWN-").append(i).append(",01/12/2026,08:00\n");
    }

    HttpResponse<String> importRes =
        admin.postMultipart(
            "/api/v1/companies/" + companyId + "/attendance-imports?mappingId=" + mappingId,
            "file",
            "punches.csv",
            "text/csv",
            csv.toString().getBytes(StandardCharsets.UTF_8));
    assertThat(importRes.statusCode()).isEqualTo(200);
    JsonNode res = json.readTree(importRes.body());
    assertThat(res.get("totalRows").asInt()).isEqualTo(15);
    assertThat(res.get("insertedCount").asInt()).isEqualTo(5);
    assertThat(res.get("errorCount").asInt()).isEqualTo(10);
    assertThat(res.get("errors").size()).isEqualTo(10);
  }

  @Test
  void importsWiseEyeStatementSkipsDuplicatesAndLinksUnknownCodes() throws Exception {
    UUID companyId = createCompany("ATW");
    UUID unitId = createUnit(companyId, "Văn phòng");
    String known = "WE" + SEQ.incrementAndGet() % 100000;
    String unknown = "WX" + SEQ.incrementAndGet() % 100000;
    createEmployee(companyId, unitId, "we-" + UUID.randomUUID() + "@hrm.local", known);
    String later = createEmployeeId(companyId, unitId, "wx-" + UUID.randomUUID() + "@hrm.local");
    byte[] file =
        new WiseEyeWorkbook(YearMonth.of(2026, 11))
            .unit("Phòng HCNS")
            .employee(
                1,
                known,
                "Nhân viên A",
                new String[] {"Off", "08:31", "V"},
                new String[] {null, "17:42", null},
                1,
                0,
                8,
                0,
                1,
                1,
                0,
                0,
                0,
                0,
                0,
                1,
                0,
                0,
                0)
            .employee(
                2,
                unknown,
                "Nhân viên B",
                new String[] {"Off", "08:05"},
                new String[] {null, "17:30"},
                1,
                0,
                8,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                0)
            .bytes();
    String url = "/api/v1/companies/" + companyId + "/attendance-imports?format=WISE_EYE_ON39";

    // AC7 + AC10: the known code's two punches are stored, the unknown one is reported with its
    // name
    JsonNode first = json.readTree(upload(url, file).body());
    assertThat(first.get("format").asString()).isEqualTo("WISE_EYE_ON39");
    assertThat(first.get("periodFrom").asString()).isEqualTo("2026-11-01");
    assertThat(first.get("totalRows").asInt()).isEqualTo(4);
    assertThat(first.get("insertedCount").asInt()).isEqualTo(2);
    assertThat(first.get("errorCount").asInt()).isEqualTo(2);
    JsonNode unmatched = first.get("unmatchedCodes");
    assertThat(unmatched).hasSize(1);
    assertThat(unmatched.get(0).get("attendanceCode").asString()).isEqualTo(unknown);
    assertThat(unmatched.get(0).get("employeeName").asString()).isEqualTo("Nhân viên B");
    assertThat(unmatched.get(0).get("punches").asInt()).isEqualTo(2);

    // AC8: the machine totals are kept for comparison
    JsonNode totals =
        json.readTree(
            admin
                .get(
                    "/api/v1/attendance-imports/"
                        + first.get("batchId").asString()
                        + "/machine-totals")
                .body());
    assertThat(totals).hasSize(2);
    assertThat(totals.get(0).get("unit").asString()).isEqualTo("Phòng HCNS");
    assertThat(totals.get(0).get("totals").get("lateMinutes").asInt()).isEqualTo(1);

    // AC28: link the unknown code, then the same file adds only its punches (AC9: no duplicates)
    HttpResponse<String> link =
        admin.post(
            "/api/v1/companies/" + companyId + "/attendance-code-links",
            json.writeValueAsString(Map.of("attendanceCode", unknown, "employeeId", later)));
    assertThat(link.statusCode()).as(link.body()).isEqualTo(204);
    JsonNode second = json.readTree(upload(url, file).body());
    assertThat(second.get("insertedCount").asInt()).isEqualTo(2);
    assertThat(second.get("skippedDuplicates").asInt()).isEqualTo(2);
    assertThat(second.get("unmatchedCodes")).isEmpty();

    // the code is now taken: linking it to someone else is a conflict
    HttpResponse<String> again =
        admin.post(
            "/api/v1/companies/" + companyId + "/attendance-code-links",
            json.writeValueAsString(
                Map.of(
                    "attendanceCode",
                    unknown,
                    "employeeId",
                    createEmployeeId(
                        companyId, unitId, "wy-" + UUID.randomUUID() + "@hrm.local"))));
    assertThat(again.statusCode()).isEqualTo(409);
  }

  @Test
  void refusesFilesThatAreNotWiseEyeStatements() throws Exception {
    UUID companyId = createCompany("ATX");
    HttpResponse<String> res =
        upload(
            "/api/v1/companies/" + companyId + "/attendance-imports?format=WISE_EYE_ON39",
            buildXlsx3000(List.of("A")));
    assertThat(res.statusCode()).isEqualTo(400);
    assertThat(json.readTree(res.body()).get("code").asString())
        .isEqualTo("ATT_INVALID_IMPORT_FILE");
  }

  @Test
  void refusesHostileTimekeeperWorkbookWith422() throws Exception {
    UUID companyId = createCompany("ATH");
    HttpResponse<String> mapRes =
        admin.post(
            "/api/v1/companies/" + companyId + "/attendance-import-mappings",
            json.writeValueAsString(
                Map.of(
                    "name", "Hostile Check",
                    "attendanceCodeColumn", "Mã CC",
                    "timeMode", "SINGLE",
                    "datetimeColumn", "Thời gian",
                    "datetimeFormat", "yyyy-MM-dd HH:mm:ss",
                    "headerRow", 1)));
    assertThat(mapRes.statusCode()).isEqualTo(201);
    UUID mappingId = UUID.fromString(json.readTree(mapRes.body()).get("id").asString());

    HttpResponse<String> res =
        upload(
            "/api/v1/companies/" + companyId + "/attendance-imports?mappingId=" + mappingId,
            ExcelSecurityFixtures.corruptedEarlyCrcZip(42));
    assertThat(res.statusCode()).isEqualTo(422);
    assertThat(json.readTree(res.body()).get("code").asString())
        .isEqualTo("ATT_INVALID_IMPORT_FILE");
  }

  private HttpResponse<String> upload(String url, byte[] xlsx) {
    return admin.postMultipart(
        url,
        "file",
        "T11.26.xlsx",
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        xlsx);
  }

  private String createEmployeeId(UUID companyId, UUID unitId, String email) throws Exception {
    String code = createEmployeeAndReturnCode(companyId, unitId, email, null);
    return owner.queryForObject(
        "select id::text from emp_employee where company_id = ? and code = ?",
        String.class,
        companyId,
        code);
  }

  private static byte[] buildXlsx3000(List<String> codes) throws Exception {
    try (XSSFWorkbook wb = new XSSFWorkbook();
        ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      Sheet sheet = wb.createSheet("Punches");
      Row header = sheet.createRow(0);
      header.createCell(0).setCellValue("Mã CC");
      header.createCell(1).setCellValue("Thời gian");
      int rowNum = 1;
      for (int c = 0; c < codes.size(); c++) {
        String code = codes.get(c);
        for (int p = 0; p < 100; p++) {
          int day = (p / 4) + 1;
          int hour = 7 + (p % 4) * 3;
          Row r = sheet.createRow(rowNum++);
          r.createCell(0).setCellValue(code);
          r.createCell(1).setCellValue(String.format("2026-12-%02d %02d:00:00", day, hour));
        }
      }
      wb.write(out);
      return out.toByteArray();
    }
  }

  private UUID createCompany(String prefix) throws Exception {
    String code = prefix + SEQ.incrementAndGet() % 10000;
    HttpResponse<String> res =
        admin.post(
            "/api/v1/companies",
            json.writeValueAsString(
                Map.of("code", code, "name", "Company " + code, "employeeCodePrefix", code)));
    assertThat(res.statusCode()).isEqualTo(201);
    return UUID.fromString(json.readTree(res.body()).get("id").asString());
  }

  private UUID createUnit(UUID companyId, String name) throws Exception {
    HttpResponse<String> res =
        admin.post(
            "/api/v1/companies/" + companyId + "/units",
            json.writeValueAsString(
                Map.of(
                    "code", "U" + SEQ.incrementAndGet() % 100000, "name", name, "type", "BRANCH")));
    assertThat(res.statusCode()).isEqualTo(201);
    return UUID.fromString(json.readTree(res.body()).get("id").asString());
  }

  private void createEmployee(UUID companyId, UUID unitId, String email, String attendanceCode)
      throws Exception {
    createEmployeeAndReturnCode(companyId, unitId, email, attendanceCode);
  }

  private String createEmployeeAndReturnCode(
      UUID companyId, UUID unitId, String email, String attendanceCode) throws Exception {
    long n = SEQ.incrementAndGet();
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("companyId", companyId);
    body.put("unitId", unitId);
    body.put("fullName", "Nhân viên Import");
    body.put("dateOfBirth", "1995-05-10");
    body.put("gender", "MALE");
    body.put("nationalId", String.format("%012d", n));
    body.put("phone", String.format("09%08d", n % 100_000_000L));
    body.put("email", email);
    body.put("hireDate", "2024-01-01");
    body.put("jobTitle", "Công nhân");
    if (attendanceCode != null) {
      body.put("attendanceCode", attendanceCode);
    }
    HttpResponse<String> res = admin.post("/api/v1/employees", json.writeValueAsString(body));
    assertThat(res.statusCode()).isEqualTo(201);
    return json.readTree(res.body()).get("code").asString();
  }

  private UUID createAccount(boolean sysAdmin) {
    String email = "att-imp-" + UUID.randomUUID() + "@hrm.local";
    Account account = new Account(email, passwordEncoder.encode(PASSWORD), AccountStatus.ACTIVE);
    if (sysAdmin) {
      account.grantSystemAdmin();
    }
    Account saved = accounts.save(account);
    if (organization.groupId() == null) {
      owner.execute(
          "insert into org_group (id, code, name, created_at, updated_at)"
              + " values (gen_random_uuid(), 'DEFAULT', 'Default', now(), now())"
              + " on conflict do nothing");
    }
    return saved.getId();
  }

  private ApiClient login(UUID accountId) {
    String email = accounts.findById(accountId).orElseThrow().getEmail();
    ApiClient c = new ApiClient(port);
    clients.add(c);
    return c.login(email, PASSWORD);
  }
}
