package vn.hrmpig;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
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
import vn.hrmpig.identity.internal.entity.Account;
import vn.hrmpig.identity.internal.entity.AccountStatus;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.support.ApiClient;
import vn.hrmpig.support.IntegrationTestSupport;

/** TASK-036 AC5–AC6: opening leave balances and contracts from Excel, all or nothing. */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
class OpeningDataImportIntegrationTest extends IntegrationTestSupport {

  private static final String PASSWORD = "open-imp-password-123"; // kit:allow-secret
  private static final AtomicLong SEQ = new AtomicLong(985_000_000_000L);
  private static final String XLSX =
      "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
  private static final String REASON = "Số dư đầu kỳ";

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
    admin = login(createAccount());
  }

  @AfterEach
  void tearDown() {
    clients.forEach(ApiClient::close);
    clients.clear();
  }

  @Test
  void imports200OpeningBalancesOnceEach() throws Exception {
    UUID companyId = createCompany("OPL");
    UUID unitId = createUnit(companyId);
    List<List<String>> rows = new ArrayList<>();
    for (int i = 0; i < 200; i++) {
      String code = createEmployee(companyId, unitId);
      rows.add(List.of(code, "2026", i % 2 == 0 ? "3,5" : "12"));
    }
    byte[] file = workbook(List.of("Mã nhân viên", "Năm", "Số dư đầu kỳ", "Ghi chú"), rows);

    HttpResponse<String> res = upload(companyId, "leave-balances/opening-imports", file);
    assertThat(res.statusCode()).as(res.body()).isEqualTo(200);
    assertThat(json.readTree(res.body()).get("imported").asInt()).isEqualTo(200);
    assertThat(
            count(
                "select count(*) from lv_balance where company_id = ? and year = 2026", companyId))
        .isEqualTo(200);
    assertThat(
            count(
                "select count(*) from lv_adjustment where company_id = ? and year = 2026 and reason"
                    + " = '"
                    + REASON
                    + "' and delta_days in (3.5, 12)",
                companyId))
        .isEqualTo(200);
    assertThat(
            count(
                "select count(*) from lv_balance where company_id = ? and adjusted in (3.5, 12)",
                companyId))
        .isEqualTo(200);

    HttpResponse<String> again = upload(companyId, "leave-balances/opening-imports", file);
    assertThat(again.statusCode()).isEqualTo(422);
    JsonNode problem = json.readTree(again.body());
    assertThat(problem.get("code").asString()).isEqualTo("COMMON_IMPORT_ROWS_INVALID");
    assertThat(problem.get("errors")).hasSize(200);
    assertThat(
            count(
                "select count(*) from lv_adjustment where company_id = ? and reason = '"
                    + REASON
                    + "'",
                companyId))
        .isEqualTo(200);
  }

  @Test
  void oneUnknownEmployeeRefusesTheWholeContractFile() throws Exception {
    UUID companyId = createCompany("OPC");
    UUID unitId = createUnit(companyId);
    String first = createEmployee(companyId, unitId);
    String second = createEmployee(companyId, unitId);
    List<String> header =
        List.of("Mã nhân viên", "Số hợp đồng", "Loại hợp đồng", "Ngày bắt đầu", "Ngày kết thúc");
    String n = String.valueOf(SEQ.incrementAndGet());
    List<List<String>> rows =
        List.of(
            List.of(first, "HD-" + n + "-1", "Thử việc", "01/01/2024", "28/02/2024"),
            List.of(first, "HD-" + n + "-2", "Không thời hạn", "01/03/2024", ""),
            List.of("KHONG-CO-" + n, "HD-" + n + "-3", "Có thời hạn", "01/01/2024", "31/12/2025"),
            List.of(second, "HD-" + n + "-4", "Có thời hạn", "01/01/2024", "31/12/2025"));

    HttpResponse<String> res = upload(companyId, "contract-imports", workbook(header, rows));
    assertThat(res.statusCode()).as(res.body()).isEqualTo(422);
    JsonNode problem = json.readTree(res.body());
    assertThat(problem.get("code").asString()).isEqualTo("COMMON_IMPORT_ROWS_INVALID");
    assertThat(problem.get("totalRows").asInt()).isEqualTo(4);
    JsonNode errors = problem.get("errors");
    assertThat(errors).hasSize(1);
    assertThat(errors.get(0).get("row").asInt()).isEqualTo(4);
    assertThat(errors.get(0).get("column").asString()).isEqualTo("Mã nhân viên");
    assertThat(count("select count(*) from emp_contract where company_id = ?", companyId)).isZero();

    HttpResponse<byte[]> report =
        admin.postBytes(
            "/api/v1/import-error-reports",
            json.writeValueAsString(Map.of("errors", json.treeToValue(errors, List.class))));
    assertThat(report.statusCode()).isEqualTo(200);
    try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(report.body()))) {
      Sheet sheet = wb.getSheet("Lỗi");
      assertThat(sheet.getLastRowNum()).isEqualTo(1);
      assertThat(sheet.getRow(1).getCell(0).getNumericCellValue()).isEqualTo(4);
      assertThat(sheet.getRow(1).getCell(2).getStringCellValue()).contains("KHONG-CO-" + n);
    }

    List<List<String>> fixed = List.of(rows.get(0), rows.get(1), rows.get(3));
    HttpResponse<String> ok = upload(companyId, "contract-imports", workbook(header, fixed));
    assertThat(ok.statusCode()).as(ok.body()).isEqualTo(200);
    assertThat(json.readTree(ok.body()).get("imported").asInt()).isEqualTo(3);
    assertThat(count("select count(*) from emp_contract where company_id = ?", companyId))
        .isEqualTo(3);

    HttpResponse<String> overlapping =
        upload(
            companyId,
            "contract-imports",
            workbook(
                header,
                List.of(
                    List.of(second, "HD-" + n + "-5", "Thử việc", "01/06/2025", "30/06/2025"))));
    assertThat(overlapping.statusCode()).isEqualTo(422);
    assertThat(json.readTree(overlapping.body()).get("errors").get(0).get("message").asString())
        .contains("Trùng thời gian");
  }

  @Test
  void fileWithoutRequiredColumnsIsRefused() throws Exception {
    UUID companyId = createCompany("OPF");
    HttpResponse<String> res =
        upload(
            companyId,
            "contract-imports",
            workbook(List.of("Mã nhân viên", "Số hợp đồng"), List.of(List.of("X", "Y"))));
    assertThat(res.statusCode()).isEqualTo(422);
    JsonNode problem = json.readTree(res.body());
    assertThat(problem.get("code").asString()).isEqualTo("COMMON_IMPORT_FILE_INVALID");
    assertThat(problem.get("missingColumns")).hasSize(2);

    HttpResponse<String> notExcel =
        admin.postMultipart(
            "/api/v1/companies/" + companyId + "/contract-imports",
            "file",
            "a.xlsx",
            XLSX,
            "not a workbook".getBytes(java.nio.charset.StandardCharsets.UTF_8));
    assertThat(notExcel.statusCode()).isEqualTo(422);

    assertThat(admin.getBytes("/api/v1/contract-import-template").statusCode()).isEqualTo(200);
    assertThat(admin.getBytes("/api/v1/leave-opening-import-template").statusCode()).isEqualTo(200);
  }

  private HttpResponse<String> upload(UUID companyId, String path, byte[] file) {
    return admin.postMultipart(
        "/api/v1/companies/" + companyId + "/" + path, "file", "data.xlsx", XLSX, file);
  }

  private long count(String sql, UUID companyId) {
    Long n = owner.queryForObject(sql, Long.class, companyId);
    return n == null ? 0 : n;
  }

  private static byte[] workbook(List<String> header, List<List<String>> rows) throws Exception {
    try (XSSFWorkbook wb = new XSSFWorkbook();
        ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      Sheet sheet = wb.createSheet("Dữ liệu");
      Row top = sheet.createRow(0);
      for (int c = 0; c < header.size(); c++) {
        top.createCell(c).setCellValue(header.get(c));
      }
      for (int r = 0; r < rows.size(); r++) {
        Row row = sheet.createRow(r + 1);
        List<String> values = rows.get(r);
        for (int c = 0; c < values.size(); c++) {
          if (!values.get(c).isEmpty()) {
            row.createCell(c).setCellValue(values.get(c));
          }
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

  private UUID createUnit(UUID companyId) throws Exception {
    HttpResponse<String> res =
        admin.post(
            "/api/v1/companies/" + companyId + "/units",
            json.writeValueAsString(
                Map.of(
                    "code",
                    "U" + SEQ.incrementAndGet() % 100000,
                    "name",
                    "Nhà máy",
                    "type",
                    "BRANCH")));
    assertThat(res.statusCode()).isEqualTo(201);
    return UUID.fromString(json.readTree(res.body()).get("id").asString());
  }

  private String createEmployee(UUID companyId, UUID unitId) throws Exception {
    long n = SEQ.incrementAndGet();
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("companyId", companyId);
    body.put("unitId", unitId);
    body.put("fullName", "Nhân viên Đầu kỳ");
    body.put("dateOfBirth", "1995-05-10");
    body.put("gender", "MALE");
    body.put("nationalId", String.format("%012d", n));
    body.put("phone", String.format("09%08d", n % 100_000_000L));
    body.put("email", "open-" + n + "@hrm.local");
    body.put("hireDate", "2024-01-01");
    body.put("jobTitle", "Công nhân");
    HttpResponse<String> res = admin.post("/api/v1/employees", json.writeValueAsString(body));
    assertThat(res.statusCode()).as(res.body()).isEqualTo(201);
    return json.readTree(res.body()).get("code").asString();
  }

  private UUID createAccount() {
    String email = "open-imp-" + UUID.randomUUID() + "@hrm.local";
    Account account = new Account(email, passwordEncoder.encode(PASSWORD), AccountStatus.ACTIVE);
    account.grantSystemAdmin();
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
