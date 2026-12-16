package vn.hrmpig;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.net.http.HttpResponse;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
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
import org.springframework.dao.DataIntegrityViolationException;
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

  @Test
  void concurrentOpeningBalanceIsRejectedByTheDatabase() throws Exception {
    UUID companyId = createCompany("OPC2");
    UUID unitId = createUnit(companyId);
    String code = createEmployee(companyId, unitId);
    UUID employeeId =
        owner.queryForObject(
            "select id from emp_employee where company_id = ? and code = ?",
            UUID.class,
            companyId,
            code);
    List<String> header = List.of("Mã nhân viên", "Năm", "Số dư đầu kỳ", "Ghi chú");
    // Pre-create the lv_balance row with 0 days so a concurrent request will lock it.
    HttpResponse<String> seed =
        upload(
            companyId,
            "leave-balances/opening-imports",
            workbook(header, List.of(List.of(code, "2026", "0"))));
    assertThat(seed.statusCode()).as(seed.body()).isEqualTo(200);

    byte[] concurrentFile = workbook(header, List.of(List.of(code, "2026", "5")));
    CompletableFuture<HttpResponse<String>> uploadFuture;
    try (Connection conn2 =
        DriverManager.getConnection(
            POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())) {
      conn2.setAutoCommit(false);
      try (PreparedStatement lockStmt =
          conn2.prepareStatement(
              "select id from lv_balance where employee_id = ? and year = 2026 for update")) {
        lockStmt.setObject(1, employeeId);
        lockStmt.executeQuery();
      }

      uploadFuture =
          CompletableFuture.supplyAsync(
              () -> upload(companyId, "leave-balances/opening-imports", concurrentFile));

      long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
      boolean waiting = false;
      while (System.nanoTime() < deadline) {
        Integer n =
            owner.queryForObject(
                "select count(*) from pg_stat_activity where wait_event_type = 'Lock'"
                    + " and state = 'active' and query like '%lv_balance%'",
                Integer.class);
        if (n != null && n > 0) {
          waiting = true;
          break;
        }
        Thread.sleep(25);
      }
      assertThat(waiting).isTrue();

      try (PreparedStatement ins =
          conn2.prepareStatement(
              "insert into lv_adjustment (id, group_id, company_id, employee_id, year,"
                  + " delta_days, reason, created_at, updated_at, version)"
                  + " values (gen_random_uuid(), ?, ?, ?, 2026, 5.0, ?, now(), now(), 0)")) {
        ins.setObject(1, organization.groupId());
        ins.setObject(2, companyId);
        ins.setObject(3, employeeId);
        ins.setString(4, REASON);
        ins.executeUpdate();
      }
      try (PreparedStatement upd =
          conn2.prepareStatement(
              "update lv_balance set adjusted = 5.0 where employee_id = ? and year = 2026")) {
        upd.setObject(1, employeeId);
        upd.executeUpdate();
      }
      conn2.commit();
    }

    HttpResponse<String> res = uploadFuture.get(10, TimeUnit.SECONDS);
    assertThat(res.statusCode()).as(res.body()).isEqualTo(422);
    JsonNode problem = json.readTree(res.body());
    assertThat(problem.get("code").asString()).isEqualTo("COMMON_IMPORT_ROWS_INVALID");
    JsonNode errors = problem.get("errors");
    assertThat(errors).hasSize(1);
    assertThat(errors.get(0).get("row").asInt()).isEqualTo(2);
    assertThat(errors.get(0).get("column").asString()).isEqualTo("Mã nhân viên");
    assertThat(errors.get(0).get("message").asString()).contains("đã có số dư đầu kỳ năm 2026");

    BigDecimal adjusted =
        owner.queryForObject(
            "select adjusted from lv_balance where employee_id = ? and year = 2026",
            BigDecimal.class,
            employeeId);
    assertThat(adjusted).isEqualByComparingTo("5.0");
    assertThat(
            count(
                "select count(*) from lv_adjustment where company_id = ? and reason = '"
                    + REASON
                    + "'",
                companyId))
        .isEqualTo(1);

    // Partial unique index still permits other adjustment reasons, while blocking duplicate
    // opening.
    owner.update(
        "insert into lv_adjustment (id, group_id, company_id, employee_id, year,"
            + " delta_days, reason, created_at, updated_at, version)"
            + " values (gen_random_uuid(), ?, ?, ?, 2026, 1.0, 'Điều chỉnh khác', now(), now(), 0)",
        organization.groupId(),
        companyId,
        employeeId);
    org.assertj.core.api.Assertions.assertThatThrownBy(() ->
            owner.update(
                "insert into lv_adjustment (id, group_id, company_id, employee_id, year,"
                    + " delta_days, reason, created_at, updated_at, version)"
                    + " values (gen_random_uuid(), ?, ?, ?, 2026, 2.0, ?, now(), now(), 0)",
                organization.groupId(),
                companyId,
                employeeId,
                REASON))
        .isInstanceOf(DataIntegrityViolationException.class);

    // Concurrent race when NO lv_balance row exists yet: one succeeds (200), the other hits the
    // partial unique index under the ledger advisory lock and gets 422 (never 409 on lv_balance).
    String freshCode = createEmployee(companyId, unitId);
    UUID freshId =
        owner.queryForObject(
            "select id from emp_employee where company_id = ? and code = ?",
            UUID.class,
            companyId,
            freshCode);
    byte[] freshFile = workbook(header, List.of(List.of(freshCode, "2026", "5")));
    ApiClient admin2 = login(createAccount());
    CyclicBarrier barrier = new CyclicBarrier(2);
    CompletableFuture<HttpResponse<String>> first =
        CompletableFuture.supplyAsync(() -> {
          try {
            barrier.await(5, TimeUnit.SECONDS);
          } catch (Exception e) {
            throw new RuntimeException(e);
          }
          return admin.postMultipart(
              "/api/v1/companies/" + companyId + "/leave-balances/opening-imports",
              "file",
              "data.xlsx",
              XLSX,
              freshFile);
        });
    CompletableFuture<HttpResponse<String>> second =
        CompletableFuture.supplyAsync(() -> {
          try {
            barrier.await(5, TimeUnit.SECONDS);
          } catch (Exception e) {
            throw new RuntimeException(e);
          }
          return admin2.postMultipart(
              "/api/v1/companies/" + companyId + "/leave-balances/opening-imports",
              "file",
              "data.xlsx",
              XLSX,
              freshFile);
        });
    HttpResponse<String> r1 = first.get(15, TimeUnit.SECONDS);
    HttpResponse<String> r2 = second.get(15, TimeUnit.SECONDS);
    assertThat(List.of(r1.statusCode(), r2.statusCode()))
        .as("r1=%s r2=%s", r1.body(), r2.body())
        .containsExactlyInAnyOrder(200, 422);
    HttpResponse<String> rejected = r1.statusCode() == 422 ? r1 : r2;
    JsonNode rejectedBody = json.readTree(rejected.body());
    assertThat(rejectedBody.get("code").asString()).isEqualTo("COMMON_IMPORT_ROWS_INVALID");
    assertThat(rejectedBody.get("errors").get(0).get("message").asString())
        .contains("đã có số dư đầu kỳ năm 2026");
    BigDecimal freshAdjusted =
        owner.queryForObject(
            "select adjusted from lv_balance where employee_id = ? and year = 2026",
            BigDecimal.class,
            freshId);
    assertThat(freshAdjusted).isEqualByComparingTo("5.0");
    assertThat(
            owner.queryForObject(
                "select count(*) from lv_adjustment where employee_id = ? and reason = ?",
                Long.class,
                freshId,
                REASON))
        .isEqualTo(1L);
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
