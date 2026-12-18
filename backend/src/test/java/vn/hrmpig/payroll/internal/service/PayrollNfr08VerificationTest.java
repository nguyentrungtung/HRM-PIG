package vn.hrmpig.payroll.internal.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.attendance.EmployeeTimesheetSummary;
import vn.hrmpig.payroll.OvertimeRatesDto;
import vn.hrmpig.payroll.internal.dto.FamilyDeductionPayload;
import vn.hrmpig.payroll.internal.dto.FormulaItemKind;
import vn.hrmpig.payroll.internal.dto.FormulaItemResponse;
import vn.hrmpig.payroll.internal.dto.InsurancePayload;
import vn.hrmpig.payroll.internal.dto.InsurancePayload.InsuranceItemPayload;
import vn.hrmpig.payroll.internal.dto.PayrollConfigSnapshot;
import vn.hrmpig.payroll.internal.dto.PayslipDetailPayload.PayslipLineDto;
import vn.hrmpig.payroll.internal.dto.PitPayload;
import vn.hrmpig.payroll.internal.dto.PitPayload.PitBracketPayload;
import vn.hrmpig.payroll.internal.entity.EmployeeSalary;
import vn.hrmpig.payroll.internal.entity.SalaryValues;
import vn.hrmpig.payroll.internal.service.PayrollCalculationEngine.ComputedPayslip;
import vn.hrmpig.payroll.internal.service.PayrollCalculationEngine.EmployeeCalcInput;
import vn.hrmpig.payroll.internal.service.PayrollCalculationEngine.PreparedRun;
import vn.hrmpig.payroll.internal.service.formula.FormulaEvaluator;
import vn.hrmpig.payroll.internal.service.formula.FormulaParser;
import vn.hrmpig.payroll.internal.service.formula.FormulaSetValidator;
import vn.hrmpig.payroll.internal.service.tax.TaxCalculator;

/**
 * Data-driven NFR-08 verification against Vietnam statutory payroll reference cases (100% match to
 * single VND — TC-01b, AC1, AC3). Additional HR spreadsheets can be appended to {@code
 * payroll/nfr08-reference-cases.json} without changing test code.
 */
class PayrollNfr08VerificationTest {

  private final JsonMapper json = JsonMapper.builder().build();
  private final PayrollCalculationEngine engine =
      new PayrollCalculationEngine(
          new FormulaSetValidator(new FormulaParser()),
          new FormulaEvaluator(),
          new TaxCalculator(),
          json);

  @Test
  void matchesVietnamStatutoryReferenceCasesToSingleVnd() throws Exception {
    PreparedRun prepared = engine.prepare(vietnamStandardSnapshot());
    try (InputStream in = getClass().getResourceAsStream("/payroll/nfr08-reference-cases.json")) {
      assertThat(in).isNotNull();
      JsonNode root = json.readTree(in);
      JsonNode cases = root.get("cases");
      assertThat(cases.size()).isGreaterThanOrEqualTo(18);
      for (JsonNode c : cases) {
        verifyOneCase(prepared, c);
      }
    }
  }

  @Test
  void switchesStatutoryDeductionAndInsuranceCapsWithoutCodeChanges() {
    PayrollConfigSnapshot base = vietnamStandardSnapshot();
    PayrollConfigSnapshot updated =
        new PayrollConfigSnapshot(
            base.formulaVersion(),
            base.items(),
            new InsurancePayload(
                List.of(
                    new InsuranceItemPayload(
                        "BHXH", new BigDecimal("8"), new BigDecimal("50000000")),
                    new InsuranceItemPayload(
                        "BHYT", new BigDecimal("1.5"), new BigDecimal("50000000")),
                    new InsuranceItemPayload(
                        "BHTN", new BigDecimal("1"), new BigDecimal("100000000")))),
            base.pit(),
            new FamilyDeductionPayload(new BigDecimal("15500000"), new BigDecimal("6200000")),
            base.overtimeRates());
    EmployeeSalary salary =
        new EmployeeSalary(
            UUID.randomUUID(),
            UUID.randomUUID(),
            UUID.randomUUID(),
            new SalaryValues(
                LocalDate.of(2027, 7, 1),
                60_000_000L,
                60_000_000L,
                0L,
                0L,
                null,
                1,
                null,
                null,
                null,
                null));
    EmployeeTimesheetSummary att =
        new EmployeeTimesheetSummary(
            "CLOSED",
            new BigDecimal("22"),
            new BigDecimal("22"),
            new BigDecimal("22"),
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            0,
            0,
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            BigDecimal.ZERO);
    ComputedPayslip res =
        engine.compute(engine.prepare(updated), new EmployeeCalcInput(att, 22, salary, 0L, 0L));
    // BHXH=4_000_000, BHYT=750_000, BHTN=600_000 -> total ins = 5_350_000
    // GTGC = 15_500_000 + 6_200_000 = 21_700_000
    // TNTT = 60_000_000 - 5_350_000 - 21_700_000 = 32_950_000 (bracket 5)
    // PIT = 4_750_000 + (950_000 * 25%) = 4_987_500 -> Net = 60_000_000 - 5_350_000 - 4_987_500
    assertThat(res.money().insuranceAmount()).isEqualTo(5_350_000L);
    assertThat(res.money().taxableIncomeAmount()).isEqualTo(32_950_000L);
    assertThat(res.money().pitAmount()).isEqualTo(4_987_500L);
    assertThat(res.money().netAmount()).isEqualTo(49_662_500L);
  }

  private void verifyOneCase(PreparedRun prepared, JsonNode c) {
    String caseName = c.get("name").asString();
    EmployeeSalary salary =
        new EmployeeSalary(
            UUID.randomUUID(),
            UUID.randomUUID(),
            UUID.randomUUID(),
            new SalaryValues(
                LocalDate.of(2027, 1, 1),
                c.get("baseSalary").asLong(),
                c.get("insuranceSalary").asLong(),
                c.get("taxableAllowance").asLong(),
                c.get("nonTaxableAllowance").asLong(),
                null,
                c.get("dependents").asInt(),
                null,
                null,
                null,
                null));
    EmployeeTimesheetSummary att =
        new EmployeeTimesheetSummary(
            "CLOSED",
            new BigDecimal(c.get("standardUnits").asString()),
            new BigDecimal(c.get("paidUnits").asString()),
            new BigDecimal(c.get("paidUnits").asString()),
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            0,
            0,
            new BigDecimal(c.get("otWeekday").asString()),
            new BigDecimal(c.get("otWeeklyOff").asString()),
            new BigDecimal(c.get("otHoliday").asString()));
    ComputedPayslip result =
        engine.compute(
            prepared,
            new EmployeeCalcInput(
                att, 22, salary, c.get("bonus").asLong(), c.get("otherDeduction").asLong()));
    Map<String, Long> actualByCode =
        result.detail().items().stream()
            .collect(Collectors.toMap(PayslipLineDto::code, PayslipLineDto::amount));

    c.get("expected")
        .properties()
        .forEach(entry ->
            assertThat(actualByCode.get(entry.getKey()))
                .as("Case '%s' item '%s'", caseName, entry.getKey())
                .isEqualTo(entry.getValue().asLong()));
    assertThat(result.money().netAmount())
        .as("Case '%s' netAmount", caseName)
        .isEqualTo(c.get("expected").get("thuc_linh").asLong());
  }

  private static PayrollConfigSnapshot vietnamStandardSnapshot() {
    List<FormulaItemResponse> items =
        List.of(
            item(
                "luong_theo_cong",
                "Lương theo công",
                FormulaItemKind.TAXABLE_INCOME,
                1,
                "if(cong_chuan > 0, luong_co_ban / cong_chuan * cong_huong_luong, 0)"),
            item(
                "luong_lam_them",
                "Lương làm thêm giờ",
                FormulaItemKind.TAXABLE_INCOME,
                2,
                "if(cong_chuan > 0, luong_co_ban / cong_chuan / 8 * (gio_lam_them_ngay_thuong *"
                    + " he_so_ot_ngay_thuong + gio_lam_them_ngay_nghi * he_so_ot_ngay_nghi +"
                    + " gio_lam_them_ngay_le * he_so_ot_ngay_le), 0)"),
            item(
                "tong_thu_nhap",
                "Tổng thu nhập",
                FormulaItemKind.TAXABLE_INCOME,
                3,
                "luong_theo_cong + luong_lam_them + phu_cap + phu_cap_khong_chiu_thue + thuong"),
            item(
                "bhxh_nld",
                "BHXH (NLĐ)",
                FormulaItemKind.DEDUCTION,
                4,
                "min(luong_dong_bh, tran_bhxh_bhyt) * ty_le_bhxh_nld"),
            item(
                "bhyt_nld",
                "BHYT (NLĐ)",
                FormulaItemKind.DEDUCTION,
                5,
                "min(luong_dong_bh, tran_bhyt) * ty_le_bhyt_nld"),
            item(
                "bhtn_nld",
                "BHTN (NLĐ)",
                FormulaItemKind.DEDUCTION,
                6,
                "min(luong_dong_bh, tran_bhtn) * ty_le_bhtn_nld"),
            item(
                "giam_tru_gia_canh",
                "Giảm trừ gia cảnh",
                FormulaItemKind.NON_TAXABLE_INCOME,
                7,
                "giam_tru_ban_than + so_nguoi_phu_thuoc * giam_tru_phu_thuoc"),
            item(
                "thu_nhap_tinh_thue",
                "Thu nhập tính thuế",
                FormulaItemKind.TAXABLE_INCOME,
                8,
                "max(0, tong_thu_nhap - phu_cap_khong_chiu_thue - bhxh_nld - bhyt_nld - bhtn_nld -"
                    + " giam_tru_gia_canh)"),
            item("thue_tncn", "Thuế TNCN", FormulaItemKind.DEDUCTION, 9, "pit(thu_nhap_tinh_thue)"),
            item(
                "thuc_linh",
                "Thực lĩnh",
                FormulaItemKind.TAXABLE_INCOME,
                10,
                "tong_thu_nhap - bhxh_nld - bhyt_nld - bhtn_nld - thue_tncn - khau_tru_khac"));
    InsurancePayload ins =
        new InsurancePayload(
            List.of(
                new InsuranceItemPayload("BHXH", new BigDecimal("8"), new BigDecimal("46800000")),
                new InsuranceItemPayload("BHYT", new BigDecimal("1.5"), new BigDecimal("46800000")),
                new InsuranceItemPayload("BHTN", new BigDecimal("1"), new BigDecimal("99200000"))));
    PitPayload pit =
        new PitPayload(
            List.of(
                new PitBracketPayload(
                    1, BigDecimal.ZERO, new BigDecimal("5000000"), new BigDecimal("5")),
                new PitBracketPayload(
                    2, new BigDecimal("5000000"), new BigDecimal("10000000"), new BigDecimal("10")),
                new PitBracketPayload(
                    3,
                    new BigDecimal("10000000"),
                    new BigDecimal("18000000"),
                    new BigDecimal("15")),
                new PitBracketPayload(
                    4,
                    new BigDecimal("18000000"),
                    new BigDecimal("32000000"),
                    new BigDecimal("20")),
                new PitBracketPayload(
                    5,
                    new BigDecimal("32000000"),
                    new BigDecimal("52000000"),
                    new BigDecimal("25")),
                new PitBracketPayload(
                    6,
                    new BigDecimal("52000000"),
                    new BigDecimal("80000000"),
                    new BigDecimal("30")),
                new PitBracketPayload(7, new BigDecimal("80000000"), null, new BigDecimal("35"))));
    return new PayrollConfigSnapshot(
        1,
        items,
        ins,
        pit,
        new FamilyDeductionPayload(new BigDecimal("11000000"), new BigDecimal("4400000")),
        new OvertimeRatesDto(150, 200, 300));
  }

  private static FormulaItemResponse item(
      String code, String name, FormulaItemKind kind, int order, String expr) {
    return new FormulaItemResponse(code, name, kind, order, expr, null);
  }
}
