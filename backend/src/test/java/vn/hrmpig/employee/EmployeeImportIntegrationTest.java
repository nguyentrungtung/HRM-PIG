package vn.hrmpig.employee;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.IntFunction;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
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
import vn.hrmpig.employee.internal.service.importing.ImportColumn;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.support.ApiClient;
import vn.hrmpig.support.HrFixture;
import vn.hrmpig.support.IntegrationTestSupport;

/** US-06 (TASK-021): importing employee records from the Excel template, in the background. */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
class EmployeeImportIntegrationTest extends IntegrationTestSupport {

  private static final String XLSX =
      "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JsonMapper json;
  @Autowired private OrganizationFacade organization;
  @MockitoBean private JavaMailSender mail;

  private HrFixture fx;
  private String company;
  private String prefix;
  private String unitCode;
  private ApiClient hr;

  @BeforeEach
  void companyWithUnit() {
    fx = new HrFixture(port, accounts, passwordEncoder, json, organization);
    prefix = "I" + HrFixture.suffix().substring(0, 5);
    company = fx.newCompany(prefix);
    unitCode = "DEV" + HrFixture.suffix().substring(0, 4);
    fx.newUnit(company, unitCode, "Phát triển");
    hr = fx.userWithRole(company, "HR");
  }

  @AfterEach
  void close() {
    fx.close();
  }

  @Test
  void importsAllValidRows() {
    String tag = HrFixture.suffix().toLowerCase();
    byte[] file = sheet(1200, i -> validRow(tag, i));

    JsonNode job = finished(upload(hr, file));

    assertThat(job.get("status").asString()).as(job.toString()).isEqualTo("SUCCEEDED");
    assertThat(job.get("createdCount").asInt()).isEqualTo(1200);
    assertThat(job.get("processedRows").asInt()).isEqualTo(1200);
    assertThat(employeesOf(company)).isEqualTo(1200);
    assertThat(
            HrFixture.owner()
                .queryForObject(
                    "select max(code) from emp_employee where company_id = ?::uuid",
                    String.class,
                    company))
        .isEqualTo(prefix + "01200");
    // BR-20: every created record is audited, including those right before a persistence clear
    assertThat(
            HrFixture.owner()
                .queryForObject(
                    "select count(*) from audit_log a join emp_employee e on e.id = a.entity_id"
                        + " where e.company_id = ?::uuid and a.action = 'CREATE'",
                    Long.class,
                    company))
        .isEqualTo(1200L);
  }

  @Test
  void rejectsWholeFileWhenAnyRowIsInvalid() {
    String taken = HrFixture.email();
    fx.admin()
        .post(
            "/api/v1/employees",
            fx.write(
                HrFixture.profile(
                    company, unitOf(), HrFixture.nationalId(), taken))); // already in the group
    String tag = HrFixture.suffix().toLowerCase();
    byte[] file =
        sheet(
            50,
            i -> {
              String[] row = validRow(tag, i);
              if (i == 13) { // data index 13 = Excel row 15 (header is row 1)
                row[ImportColumn.NATIONAL_ID.ordinal()] = "";
              }
              if (i == 38) { // Excel row 40
                row[ImportColumn.EMAIL.ordinal()] = taken.toUpperCase();
              }
              return row;
            });

    JsonNode job = finished(upload(hr, file));

    assertThat(job.get("status").asString()).isEqualTo("FAILED");
    List<String> errors = new ArrayList<>();
    job.get("errors")
        .forEach(e -> errors.add(e.get("row").asInt() + ":" + e.get("column").asString()));
    assertThat(errors).containsExactlyInAnyOrder("15:CCCD", "40:Email");
    assertThat(employeesOf(company)).isEqualTo(1);
    HttpResponse<String> report =
        hr.get("/api/v1/employees/imports/" + job.get("id").asString() + "/errors");
    assertThat(report.statusCode()).isEqualTo(200);
  }

  @Test
  void duplicatesInsideTheFileAreReported() {
    String tag = HrFixture.suffix().toLowerCase();
    byte[] file =
        sheet(
            3,
            i -> {
              String[] row = validRow(tag, i);
              if (i == 2) {
                row[ImportColumn.NATIONAL_ID.ordinal()] =
                    validRow(tag, 0)[ImportColumn.NATIONAL_ID.ordinal()];
              }
              return row;
            });

    JsonNode job = finished(upload(hr, file));

    assertThat(job.get("status").asString()).isEqualTo("FAILED");
    assertThat(job.get("errors").get(0).get("row").asInt()).isEqualTo(4);
    assertThat(job.get("errors").get(0).get("column").asString()).isEqualTo("CCCD");
    assertThat(employeesOf(company)).isZero();
  }

  @Test
  void rejectsWrongColumnsImmediately() {
    String[] titles =
        Arrays.stream(ImportColumn.titles())
            .filter(t -> !t.startsWith("CCCD"))
            .toArray(String[]::new);

    HttpResponse<String> response = upload(hr, workbook(List.<String[]>of(titles)));

    assertThat(response.statusCode()).isEqualTo(422);
    assertThat(response.body()).contains("EMPLOYEE_IMPORT_COLUMNS").contains("\"CCCD\"");
  }

  @Test
  void importNeedsCreateRight() {
    ApiClient plain = fx.userWithRole(company, "Nhân viên");
    String tag = HrFixture.suffix().toLowerCase();
    byte[] file = sheet(1, i -> validRow(tag, i));

    assertThat(upload(plain, file).statusCode()).isEqualTo(403);

    HttpResponse<String> accepted = upload(hr, file);
    String other = fx.newCompany("J" + HrFixture.suffix().substring(0, 5));
    ApiClient strangerHr = fx.userWithRole(other, "HR");
    assertThat(
            strangerHr
                .get("/api/v1/employees/imports/" + fx.read(accepted).get("id").asString())
                .statusCode())
        .isEqualTo(404);
    finished(accepted);
  }

  @Test
  void templateCanBeDownloaded() {
    HttpResponse<String> template = hr.get("/api/v1/employees/import-template");

    assertThat(template.statusCode()).isEqualTo(200);
    assertThat(template.headers().firstValue("Content-Type").orElse("")).startsWith(XLSX);
  }

  // ---------------------------------------------------------------- helpers

  private HttpResponse<String> upload(ApiClient client, byte[] file) {
    return client.postMultipart(
        "/api/v1/employees/imports?companyId=" + company, "file", "ho-so.xlsx", XLSX, file);
  }

  private JsonNode finished(HttpResponse<String> accepted) {
    assertThat(accepted.statusCode()).as(accepted.body()).isEqualTo(202);
    String id = fx.read(accepted).get("id").asString();
    JsonNode[] last = new JsonNode[1];
    await()
        .atMost(Duration.ofMinutes(2))
        .pollInterval(Duration.ofMillis(300))
        .until(() -> {
          last[0] = fx.read(hr.get("/api/v1/employees/imports/" + id));
          String status = last[0].get("status").asString();
          return "SUCCEEDED".equals(status) || "FAILED".equals(status);
        });
    return last[0];
  }

  private String[] validRow(String tag, int i) {
    String[] row = new String[ImportColumn.values().length];
    Arrays.fill(row, "");
    row[ImportColumn.FULL_NAME.ordinal()] = "Nhân viên " + i;
    row[ImportColumn.DATE_OF_BIRTH.ordinal()] = "01/05/1990";
    row[ImportColumn.GENDER.ordinal()] = i % 2 == 0 ? "Nam" : "Nữ";
    row[ImportColumn.NATIONAL_ID.ordinal()] = nationalId(tag, i);
    row[ImportColumn.PHONE.ordinal()] = "0912345678";
    row[ImportColumn.EMAIL.ordinal()] = "imp-" + tag + "-" + i + "@example.com";
    row[ImportColumn.HIRE_DATE.ordinal()] = "02/01/2024";
    row[ImportColumn.UNIT_CODE.ordinal()] = unitCode;
    row[ImportColumn.JOB_TITLE.ordinal()] = "Nhân viên";
    return row;
  }

  /** Twelve digits unique per test run and row. */
  private static String nationalId(String tag, int i) {
    long base = Math.floorMod(Long.parseLong(tag, 36), 10_000_000L);
    return String.format("%07d%05d", base, i);
  }

  private byte[] sheet(int rows, IntFunction<String[]> row) {
    List<String[]> all = new ArrayList<>();
    all.add(ImportColumn.titles());
    for (int i = 0; i < rows; i++) {
      all.add(row.apply(i));
    }
    return workbook(all);
  }

  private static byte[] workbook(List<String[]> rows) {
    try (XSSFWorkbook wb = new XSSFWorkbook()) {
      Sheet sheet = wb.createSheet("Hồ sơ");
      for (int r = 0; r < rows.size(); r++) {
        Row row = sheet.createRow(r);
        for (int c = 0; c < rows.get(r).length; c++) {
          row.createCell(c).setCellValue(rows.get(r)[c]);
        }
      }
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      wb.write(out);
      return out.toByteArray();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private String unitOf() {
    return HrFixture.owner()
        .queryForObject(
            "select id::text from org_unit where company_id = ?::uuid", String.class, company);
  }

  private static long employeesOf(String companyId) {
    return HrFixture.owner()
        .queryForObject(
            "select count(*) from emp_employee where company_id = ?::uuid", Long.class, companyId);
  }
}
