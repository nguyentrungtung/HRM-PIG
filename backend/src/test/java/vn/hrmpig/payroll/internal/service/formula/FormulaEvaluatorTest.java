package vn.hrmpig.payroll.internal.service.formula;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import vn.hrmpig.payroll.internal.dto.FormulaItemKind;
import vn.hrmpig.payroll.internal.service.PayrollErrorCode;
import vn.hrmpig.shared.BusinessException;

/** Table-driven evaluation tests for {@link FormulaEvaluator} (TC-04, TC-08, TC-10, ADR-0007). */
class FormulaEvaluatorTest {

  private final FormulaSetValidator validator = new FormulaSetValidator(new FormulaParser());
  private final FormulaEvaluator evaluator = new FormulaEvaluator();

  @Test
  void evaluatesTableDrivenFormulasAndFunctions() {
    List<FormulaItemSpec> specs =
        List.of(
            new FormulaItemSpec(
                "luong_theo_cong",
                "Lương theo công",
                FormulaItemKind.TAXABLE_INCOME,
                1,
                "luong_co_ban / cong_chuan * cong_thuc_te"),
            new FormulaItemSpec(
                "chuyen_can",
                "Chuyên cần",
                FormulaItemKind.TAXABLE_INCOME,
                2,
                "if(cong_thuc_te >= 20 && so_phut_di_muon <= 30, 500000, 0)"),
            new FormulaItemSpec(
                "an_trua",
                "Ăn trưa",
                FormulaItemKind.NON_TAXABLE_INCOME,
                3,
                "min(cong_thuc_te, cong_chuan) * 35000"),
            new FormulaItemSpec(
                "tong_thu_nhap",
                "Tổng thu nhập",
                FormulaItemKind.TAXABLE_INCOME,
                4,
                "round(luong_theo_cong + chuyen_can + an_trua, 0)"),
            new FormulaItemSpec(
                "an_toan_chia",
                "Nhánh an toàn",
                FormulaItemKind.TAXABLE_INCOME,
                5,
                "if(cong_khong_luong > 0, luong_co_ban / cong_khong_luong, max(1000, -500 +"
                    + " 2000))"),
            new FormulaItemSpec(
                "thue_tncn",
                "Thuế TNCN",
                FormulaItemKind.DEDUCTION,
                6,
                "pit(max(0, luong_theo_cong - 11000000))"));

    FormulaSetValidator.ValidatedFormulaSet validated = validator.validate(specs);
    Map<String, BigDecimal> inputs =
        Map.of(
            "luong_co_ban", new BigDecimal("10000000"),
            "cong_chuan", new BigDecimal("23"),
            "cong_thuc_te", new BigDecimal("20"),
            "so_phut_di_muon", new BigDecimal("15"),
            "cong_khong_luong", BigDecimal.ZERO);

    FormulaEvaluator.EvaluationResult result =
        evaluator.evaluate(validated, inputs, x -> x.multiply(new BigDecimal("0.05")));

    assertThat(result.byCode().get("luong_theo_cong").amount())
        .isEqualByComparingTo(new BigDecimal("8695652"));
    assertThat(result.byCode().get("luong_theo_cong").inputsUsed())
        .containsEntry("luong_co_ban", new BigDecimal("10000000"))
        .containsEntry("cong_chuan", new BigDecimal("23"))
        .containsEntry("cong_thuc_te", new BigDecimal("20"));
    assertThat(result.byCode().get("chuyen_can").amount())
        .isEqualByComparingTo(new BigDecimal("500000"));
    assertThat(result.byCode().get("an_trua").amount())
        .isEqualByComparingTo(new BigDecimal("700000"));
    assertThat(result.byCode().get("tong_thu_nhap").amount())
        .isEqualByComparingTo(new BigDecimal("9895652"));
    assertThat(result.byCode().get("an_toan_chia").amount())
        .isEqualByComparingTo(new BigDecimal("1500"));
    assertThat(result.byCode().get("thue_tncn").amount()).isEqualByComparingTo(BigDecimal.ZERO);
  }

  @Test
  void rejectsDivisionByZeroWithItemCode() {
    FormulaSetValidator.ValidatedFormulaSet validated =
        validator.validate(
            List.of(
                new FormulaItemSpec(
                    "chia_khong",
                    "Chia không",
                    FormulaItemKind.TAXABLE_INCOME,
                    1,
                    "luong_co_ban / cong_chuan")));

    assertThatThrownBy(() ->
            evaluator.evaluate(
                validated,
                Map.of("luong_co_ban", new BigDecimal("10000000"), "cong_chuan", BigDecimal.ZERO),
                null))
        .isInstanceOf(BusinessException.class)
        .satisfies(ex -> {
          BusinessException be = (BusinessException) ex;
          assertThat(be.getErrorCode()).isEqualTo(PayrollErrorCode.DIVISION_BY_ZERO);
          assertThat(be.getProperties()).containsEntry("itemCode", "chia_khong");
        });
  }

  @Test
  void rejectsMultiplicativeOverflowBeforeHugeAllocation() {
    FormulaSetValidator.ValidatedFormulaSet validated =
        validator.validate(
            List.of(
                new FormulaItemSpec("a0", "A0", FormulaItemKind.TAXABLE_INCOME, 1, "1000000000"),
                new FormulaItemSpec("a1", "A1", FormulaItemKind.TAXABLE_INCOME, 2, "a0 * a0"),
                new FormulaItemSpec("a2", "A2", FormulaItemKind.TAXABLE_INCOME, 3, "a1 * a1"),
                new FormulaItemSpec("a3", "A3", FormulaItemKind.TAXABLE_INCOME, 4, "a2 * a2"),
                new FormulaItemSpec("a4", "A4", FormulaItemKind.TAXABLE_INCOME, 5, "a3 * a3"),
                new FormulaItemSpec("a5", "A5", FormulaItemKind.TAXABLE_INCOME, 6, "a4 * a4"),
                new FormulaItemSpec("a6", "A6", FormulaItemKind.TAXABLE_INCOME, 7, "a5 * a5")));

    assertThatThrownBy(() -> evaluator.evaluate(validated, Map.of(), null))
        .isInstanceOf(BusinessException.class)
        .satisfies(ex -> {
          BusinessException be = (BusinessException) ex;
          assertThat(be.getErrorCode()).isEqualTo(PayrollErrorCode.FORMULA_OVERFLOW);
          assertThat(be.getProperties()).containsEntry("itemCode", "a6");
        });
  }
}
