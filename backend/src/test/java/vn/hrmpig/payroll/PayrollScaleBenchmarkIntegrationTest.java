package vn.hrmpig.payroll;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.math.BigDecimal;
import java.net.http.HttpResponse;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;
import vn.hrmpig.payroll.PayrollRunTestWorld.Person;
import vn.hrmpig.shared.crypto.FieldCipher;
import vn.hrmpig.support.AbstractApiIntegrationTest;
import vn.hrmpig.support.HrFixture;

/**
 * 5,000-employee payroll scale benchmark and O(1) inline adjustment / stale-payslip removal test
 * (TASK-079, AC2, SOLUTION.md §2 Q4 < 5 min, TC-03, TC-04).
 */
class PayrollScaleBenchmarkIntegrationTest extends AbstractApiIntegrationTest {

  private static final Logger LOG =
      LoggerFactory.getLogger(PayrollScaleBenchmarkIntegrationTest.class);
  private static final int DEFAULT_SCALE_EMPLOYEES = 5_000;
  private static final long MAX_WALL_CLOCK_MS = 300_000L;
  private static final int JDBC_BATCH = 500;
  private static final String BENCHMARK_MONTH = "2027-04";

  private static final List<SalaryProfile> PROFILES =
      List.of(
          new SalaryProfile(
              15_000_000L, 15_000_000L, 0L, 0L, 0, 15_000_000L, 1_575_000L, 121_250L, 13_303_750L),
          new SalaryProfile(
              25_000_000L,
              25_000_000L,
              2_000_000L,
              730_000L,
              1,
              27_730_000L,
              2_625_000L,
              647_500L,
              24_457_500L),
          new SalaryProfile(
              40_000_000L,
              40_000_000L,
              3_000_000L,
              1_000_000L,
              2,
              44_000_000L,
              4_200_000L,
              2_150_000L,
              37_650_000L),
          new SalaryProfile(
              60_000_000L,
              60_000_000L,
              0L,
              0L,
              0,
              60_000_000L,
              5_046_000L,
              7_738_500L,
              47_215_500L),
          new SalaryProfile(
              10_000_000L, 10_000_000L, 0L, 500_000L, 0, 10_500_000L, 1_050_000L, 0L, 9_450_000L));

  @Autowired private FieldCipher cipher;

  @Test
  void computes5000EmployeePayrollRunUnderFiveMinutesWithZeroErrors() {
    int targetCount = Integer.getInteger("payroll.scale.employees", DEFAULT_SCALE_EMPLOYEES);
    PayrollRunTestWorld world = new PayrollRunTestWorld(fx, owner, json, "SC", true);
    UUID groupId = organization.groupId();
    UUID companyId = UUID.fromString(world.companyId);
    UUID unitId = UUID.fromString(world.unitId);

    UUID hrEmpId =
        owner.queryForObject(
            "select id from emp_employee where company_id = ?", UUID.class, companyId);
    String hrCode =
        owner.queryForObject("select code from emp_employee where id = ?", String.class, hrEmpId);

    final long seedStartNs = System.nanoTime();
    List<SeededEmployee> seeded = new ArrayList<>(targetCount);
    seeded.add(new SeededEmployee(hrEmpId, hrCode, "Nguyễn HR", PROFILES.get(0)));
    seedEmployees(groupId, companyId, unitId, targetCount - 1, seeded);
    seedSalaries(groupId, companyId, seeded);
    seedClosedTimesheetSnapshot(groupId, companyId, unitId, BENCHMARK_MONTH, seeded);
    final long seedMs = Duration.ofNanos(System.nanoTime() - seedStartNs).toMillis();

    long expectedGross = 0L;
    long expectedIns = 0L;
    long expectedPit = 0L;
    long expectedNet = 0L;
    for (SeededEmployee e : seeded) {
      expectedGross += e.profile().gross();
      expectedIns += e.profile().insurance();
      expectedPit += e.profile().pit();
      expectedNet += e.profile().net();
    }

    final long runStartNs = System.nanoTime();
    HttpResponse<String> createRes =
        world.hr.post(world.runsUrl(), "{\"month\":\"" + BENCHMARK_MONTH + "\"}");
    final long createMs = Duration.ofNanos(System.nanoTime() - runStartNs).toMillis();
    assertThat(createRes.statusCode()).as(createRes.body()).isEqualTo(202);
    String runId = fx.read(createRes).get("id").asString();

    await()
        .atMost(Duration.ofMinutes(5))
        .pollInterval(Duration.ofMillis(250))
        .untilAsserted(() -> {
          JsonNode status = fx.read(world.hr.get(world.runsUrl() + "/" + runId));
          assertThat(status.get("calcStatus").asString()).isEqualTo("READY");
        });
    long totalMs = Duration.ofNanos(System.nanoTime() - runStartNs).toMillis();

    JsonNode run = fx.read(world.hr.get(world.runsUrl() + "/" + runId));
    assertThat(run.get("calcStatus").asString()).isEqualTo("READY");
    assertThat(run.get("calcError").isNull()).isTrue();
    assertThat(run.get("totalEmployees").asInt()).isEqualTo(targetCount);
    assertThat(run.get("processedEmployees").asInt()).isEqualTo(targetCount);
    assertThat(run.get("totalGross").asLong()).isEqualTo(expectedGross);
    assertThat(run.get("totalInsurance").asLong()).isEqualTo(expectedIns);
    assertThat(run.get("totalPit").asLong()).isEqualTo(expectedPit);
    assertThat(run.get("totalNet").asLong()).isEqualTo(expectedNet);
    assertThat(queryCount("select count(*) from pay_payslip where pay_run_id = ?::uuid", runId))
        .isEqualTo(targetCount);
    assertThat(totalMs).isLessThan(MAX_WALL_CLOCK_MS);

    // O(1) inline adjustment on employee #0 (Profile 0: +1,000,000 bonus -> +50,000 PIT, +950,000
    // net)
    String hrSlipId =
        owner.queryForObject(
            "select id::text from pay_payslip where pay_run_id = ?::uuid and employee_id = ?",
            String.class,
            runId,
            hrEmpId);
    final long patchStartNs = System.nanoTime();
    HttpResponse<String> patchRes =
        world.hr.patch(
            world.runsUrl() + "/" + runId + "/payslips/" + hrSlipId,
            "{\"version\":0,\"bonusAmount\":1000000,\"otherDeductionAmount\":0,"
                + "\"adjustmentNote\":\"Scale delta check\"}");
    final long patchMs = Duration.ofNanos(System.nanoTime() - patchStartNs).toMillis();
    assertThat(patchRes.statusCode()).as(patchRes.body()).isEqualTo(200);

    JsonNode afterPatch = fx.read(world.hr.get(world.runsUrl() + "/" + runId));
    assertThat(afterPatch.get("totalGross").asLong()).isEqualTo(expectedGross + 1_000_000L);
    assertThat(afterPatch.get("totalInsurance").asLong()).isEqualTo(expectedIns);
    assertThat(afterPatch.get("totalPit").asLong()).isEqualTo(expectedPit + 50_000L);
    assertThat(afterPatch.get("totalNet").asLong()).isEqualTo(expectedNet + 950_000L);

    LOG.info(
        "TASK-079 AC2 BENCHMARK employees={} seedMs={} createHttpMs={} totalRunMs={} "
            + "inlinePatchMs={} totalNet={}",
        targetCount,
        seedMs,
        createMs,
        totalMs,
        patchMs,
        afterPatch.get("totalNet").asLong());
  }

  @Test
  void keepsTotalsExactOnInlineDeltaAndRecalculateWithStalePayslipRemoval() {
    PayrollRunTestWorld world = new PayrollRunTestWorld(fx, owner, json, "SD", true);
    Person emp1 = world.createPerson("Trần Bình", "Nhân viên", false);
    Person emp2 = world.createPerson("Lê Cúc", "Nhân viên", false);
    world.seedSalary(emp1.empId(), 15_000_000L, 15_000_000L, 0L, 0L, 0, "001100001");
    world.seedSalary(emp2.empId(), 25_000_000L, 25_000_000L, 2_000_000L, 730_000L, 1, "001100002");

    world.closeTimesheet(BENCHMARK_MONTH, emp1.empId(), emp2.empId());
    JsonNode initial = world.createAndAwaitReady(BENCHMARK_MONTH);
    String runId = initial.get("id").asString();
    assertThat(initial.get("totalEmployees").asInt()).isEqualTo(3);

    JsonNode slip1 = world.findSlip(runId, emp1.empId());
    HttpResponse<String> patch =
        world.hr.patch(
            world.runsUrl() + "/" + runId + "/payslips/" + slip1.get("id").asString(),
            ("{\"version\":%d,\"bonusAmount\":2000000,\"otherDeductionAmount\":500000,"
                    + "\"adjustmentNote\":\"Thưởng quý\"}")
                .formatted(slip1.get("version").asLong()));
    assertThat(patch.statusCode()).as(patch.body()).isEqualTo(200);
    assertRunTotalsMatchSumOfPayslips(world, runId);

    // Mark emp2 as left before 2027-04-01 so recalculate removes the stale payslip row
    owner.update(
        "update emp_employee set leaving_on = ?, status = 'TERMINATED' where id = ?::uuid",
        Date.valueOf(LocalDate.of(2027, 3, 31)),
        emp2.empId());
    long versionBeforeRecalc =
        fx.read(world.hr.get(world.runsUrl() + "/" + runId)).get("version").asLong();
    assertThat(
            world
                .hr
                .post(
                    world.runsUrl() + "/" + runId + "/recalculate",
                    "{\"version\":" + versionBeforeRecalc + "}")
                .statusCode())
        .isEqualTo(202);
    JsonNode afterRecalc = world.awaitReady(runId, 2);
    assertThat(afterRecalc.get("totalEmployees").asInt()).isEqualTo(2);
    assertThat(queryCount("select count(*) from pay_payslip where pay_run_id = ?::uuid", runId))
        .isEqualTo(2);
    assertRunTotalsMatchSumOfPayslips(world, runId);
  }

  private void assertRunTotalsMatchSumOfPayslips(PayrollRunTestWorld world, String runId) {
    JsonNode run = fx.read(world.hr.get(world.runsUrl() + "/" + runId));
    JsonNode slips = fx.read(world.hr.get(world.runsUrl() + "/" + runId + "/payslips?size=50"));
    long gross = 0L;
    long ins = 0L;
    long pit = 0L;
    long net = 0L;
    for (JsonNode s : slips.get("content")) {
      gross += s.get("grossAmount").asLong();
      ins += s.get("insuranceAmount").asLong();
      pit += s.get("pitAmount").asLong();
      net += s.get("netAmount").asLong();
    }
    assertThat(run.get("totalGross").asLong()).isEqualTo(gross);
    assertThat(run.get("totalInsurance").asLong()).isEqualTo(ins);
    assertThat(run.get("totalPit").asLong()).isEqualTo(pit);
    assertThat(run.get("totalNet").asLong()).isEqualTo(net);
  }

  private void seedEmployees(
      UUID groupId, UUID companyId, UUID unitId, int count, List<SeededEmployee> out) {
    String sql =
        "insert into emp_employee (id, group_id, company_id, unit_id, code, full_name,"
            + " date_of_birth, gender, national_id, national_id_hash, phone, email, hire_date,"
            + " job_title, status, created_at, updated_at, version, custom_values)"
            + " values (?, ?, ?, ?, ?, ?, ?, 'MALE', ?, ?, '0912345678', ?, ?, 'Chuyên viên',"
            + " 'ACTIVE', ?, ?, 0, '{}')";
    byte[] encNationalId = cipher.encrypt("001092000001");
    String tag = HrFixture.suffix().toLowerCase();
    Date dob = Date.valueOf(LocalDate.of(1992, 6, 15));
    Date hire = Date.valueOf(LocalDate.of(2026, 1, 1));
    Timestamp now = Timestamp.from(Instant.now());

    List<Object[]> batch = new ArrayList<>(JDBC_BATCH);
    for (int i = 1; i <= count; i++) {
      UUID id = UUID.randomUUID();
      String code = String.format("SC%05d", i);
      String name = "Nhân viên Benchmark " + i;
      SalaryProfile profile = PROFILES.get(i % PROFILES.size());
      out.add(new SeededEmployee(id, code, name, profile));
      batch.add(
          new Object[] {
            id,
            groupId,
            companyId,
            unitId,
            code,
            name,
            dob,
            encNationalId,
            "sc-nid-" + id,
            "sc-" + tag + "-" + i + "@test.vn",
            hire,
            now,
            now
          });
      if (batch.size() == JDBC_BATCH) {
        owner.batchUpdate(sql, batch);
        batch.clear();
      }
    }
    if (!batch.isEmpty()) {
      owner.batchUpdate(sql, batch);
    }
  }

  private void seedSalaries(UUID groupId, UUID companyId, List<SeededEmployee> employees) {
    String sql =
        "insert into pay_employee_salary (id, group_id, company_id, employee_id, effective_from,"
            + " base_salary, insurance_salary, taxable_allowance, non_taxable_allowance,"
            + " dependents_count, bank_account, bank_name, bank_branch, created_at, updated_at,"
            + " version) values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'Vietcombank', 'SGD', ?, ?, 0)";
    Date eff = Date.valueOf(LocalDate.of(2026, 1, 1));
    Timestamp now = Timestamp.from(Instant.now());

    List<Object[]> batch = new ArrayList<>(JDBC_BATCH);
    for (int i = 0; i < employees.size(); i++) {
      SeededEmployee e = employees.get(i);
      SalaryProfile p = e.profile();
      batch.add(
          new Object[] {
            UUID.randomUUID(),
            groupId,
            companyId,
            e.id(),
            eff,
            cipher.encrypt(Long.toString(p.base())),
            cipher.encrypt(Long.toString(p.insuranceBase())),
            cipher.encrypt(Long.toString(p.taxableAllow())),
            cipher.encrypt(Long.toString(p.nonTaxAllow())),
            p.dependents(),
            cipher.encrypt(String.format("001100%06d", i + 1)),
            now,
            now
          });
      if (batch.size() == JDBC_BATCH) {
        owner.batchUpdate(sql, batch);
        batch.clear();
      }
    }
    if (!batch.isEmpty()) {
      owner.batchUpdate(sql, batch);
    }
  }

  private void seedClosedTimesheetSnapshot(
      UUID groupId, UUID companyId, UUID unitId, String month, List<SeededEmployee> employees) {
    YearMonth ym = YearMonth.parse(month);
    UUID tsId = UUID.randomUUID();
    Timestamp now = Timestamp.from(Instant.now());
    owner.update(
        "insert into att_timesheet (id, group_id, company_id, month, status, computed_at,"
            + " computed_by_name, closed_at, closed_by_name, versions, created_at, updated_at,"
            + " version) values (?, ?, ?, ?, 'CLOSED', ?, 'Nguyễn HR', ?, 'Nguyễn HR', 1, ?, ?, 0)",
        tsId,
        groupId,
        companyId,
        Date.valueOf(ym.atDay(1)),
        now,
        now,
        now,
        now);

    List<Map<String, Object>> days = buildMonthDays(ym);
    Map<String, Object> totals =
        Map.ofEntries(
            Map.entry("standardUnits", new BigDecimal("22.00")),
            Map.entry("workUnits", new BigDecimal("22.00")),
            Map.entry("paidUnits", new BigDecimal("22.00")),
            Map.entry("absentUnits", BigDecimal.ZERO),
            Map.entry("absenceUnits", Map.of()),
            Map.entry("missingDays", 0),
            Map.entry("lateCounts", List.of()),
            Map.entry("lateMinutes", 0),
            Map.entry("earlyCount", 0),
            Map.entry("earlyMinutes", 0),
            Map.entry("lateStayMinutes", 0),
            Map.entry("overtimeHours", BigDecimal.ZERO),
            Map.entry("overtimeWeightedHours", BigDecimal.ZERO),
            Map.entry("holidayUnits", BigDecimal.ZERO),
            Map.entry("unpaidUnits", BigDecimal.ZERO),
            Map.entry("insuranceUnits", BigDecimal.ZERO),
            Map.entry("noSocialInsurance", false));

    List<Map<String, Object>> rows = new ArrayList<>(employees.size());
    for (SeededEmployee e : employees) {
      rows.add(
          Map.of(
              "employeeId",
              e.id(),
              "employeeCode",
              e.code(),
              "fullName",
              e.fullName(),
              "unitId",
              unitId,
              "unitName",
              "Phòng KT",
              "days",
              days,
              "totals",
              totals));
    }
    String snapshotJson =
        json.writeValueAsString(
            Map.ofEntries(
                Map.entry("companyId", companyId),
                Map.entry("month", month),
                Map.entry("status", "CLOSED"),
                Map.entry("computedAt", Instant.now().toString()),
                Map.entry("computedByName", "Nguyễn HR"),
                Map.entry("closedAt", Instant.now().toString()),
                Map.entry("closedByName", "Nguyễn HR"),
                Map.entry("versions", 1),
                Map.entry("lateBuckets", List.of()),
                Map.entry(
                    "legend",
                    List.of(Map.of("code", "HOLIDAY", "symbol", "L", "defaultSymbol", "L"))),
                Map.entry("rows", rows)));

    owner.update(
        "insert into att_timesheet_version (id, group_id, company_id, timesheet_id, number,"
            + " closed_at, closed_by_name, close_reason, snapshot)"
            + " values (?, ?, ?, ?, 1, ?, 'Nguyễn HR', 'Benchmark', ?::jsonb)",
        UUID.randomUUID(),
        groupId,
        companyId,
        tsId,
        now,
        snapshotJson);
  }

  private static List<Map<String, Object>> buildMonthDays(YearMonth ym) {
    List<Map<String, Object>> days = new ArrayList<>(ym.lengthOfMonth());
    for (int d = 1; d <= ym.lengthOfMonth(); d++) {
      LocalDate date = ym.atDay(d);
      boolean weekday = date.getDayOfWeek().getValue() <= 5;
      days.add(
          Map.ofEntries(
              Map.entry("date", date.toString()),
              Map.entry("symbol", weekday ? "X" : "-"),
              Map.entry("standardUnits", weekday ? BigDecimal.ONE : BigDecimal.ZERO),
              Map.entry("workUnits", weekday ? BigDecimal.ONE : BigDecimal.ZERO),
              Map.entry("lateMinutes", 0),
              Map.entry("earlyMinutes", 0),
              Map.entry("lateStayMinutes", 0),
              Map.entry("overtimeHours", BigDecimal.ZERO),
              Map.entry("missingData", false),
              Map.entry("flags", List.of()),
              Map.entry("applyLeave", false),
              Map.entry("leaveApplied", BigDecimal.ZERO)));
    }
    return days;
  }

  private record SalaryProfile(
      long base,
      long insuranceBase,
      long taxableAllow,
      long nonTaxAllow,
      int dependents,
      long gross,
      long insurance,
      long pit,
      long net) {}

  private record SeededEmployee(UUID id, String code, String fullName, SalaryProfile profile) {}
}
