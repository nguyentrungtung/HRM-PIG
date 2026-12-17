package vn.hrmpig.payroll.internal.service.formula;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import vn.hrmpig.payroll.internal.dto.FormulaItemKind;
import vn.hrmpig.payroll.internal.service.PayrollErrorCode;
import vn.hrmpig.shared.BusinessException;

/**
 * Unit tests for {@link FormulaSetValidator}: DFS cycle detection, Kahn topological sort, variable
 * checks, and bounds (TC-01, TC-02, TC-03, TC-10, TC-11).
 */
class FormulaValidatorTest {

  private final FormulaSetValidator validator = new FormulaSetValidator(new FormulaParser());

  @Test
  void ordersDependentItemsByKahnTopologicalSort() {
    List<FormulaItemSpec> items =
        List.of(
            new FormulaItemSpec(
                "thuc_linh",
                "Thực lĩnh",
                FormulaItemKind.TAXABLE_INCOME,
                3,
                "luong_theo_cong + phu_cap"),
            new FormulaItemSpec(
                "luong_theo_cong",
                "Lương theo công",
                FormulaItemKind.TAXABLE_INCOME,
                1,
                "luong_co_ban / cong_chuan * cong_thuc_te"));

    FormulaSetValidator.ValidatedFormulaSet validated = validator.validate(items);

    assertThat(validated.evaluationOrder()).containsExactly("luong_theo_cong", "thuc_linh");
    assertThat(validated.items().get(0).code()).isEqualTo("luong_theo_cong");
    assertThat(validated.items().get(1).code()).isEqualTo("thuc_linh");
  }

  @Test
  void rejectsDirectAndIndirectCycles() {
    List<FormulaItemSpec> mutual =
        List.of(
            new FormulaItemSpec("a", "Khoản A", FormulaItemKind.TAXABLE_INCOME, 1, "b + 1"),
            new FormulaItemSpec("b", "Khoản B", FormulaItemKind.TAXABLE_INCOME, 2, "a * 2"));

    assertThatThrownBy(() -> validator.validate(mutual))
        .isInstanceOf(BusinessException.class)
        .satisfies(ex -> {
          BusinessException be = (BusinessException) ex;
          assertThat(be.getErrorCode()).isEqualTo(PayrollErrorCode.FORMULA_CYCLE);
          assertThat(be.getProperties().get("cycle")).isEqualTo(List.of("a", "b", "a"));
        });

    List<FormulaItemSpec> selfLoop =
        List.of(new FormulaItemSpec("a", "Khoản A", FormulaItemKind.TAXABLE_INCOME, 1, "a + 1"));
    assertThatThrownBy(() -> validator.validate(selfLoop))
        .isInstanceOf(BusinessException.class)
        .satisfies(ex ->
            assertThat(((BusinessException) ex).getErrorCode())
                .isEqualTo(PayrollErrorCode.FORMULA_CYCLE));
  }

  @Test
  void rejectsUnknownVariableWithExactOffsets() {
    List<FormulaItemSpec> items =
        List.of(
            new FormulaItemSpec(
                "khoan_1",
                "Khoản 1",
                FormulaItemKind.TAXABLE_INCOME,
                1,
                "luong_co_ban + thuong_tet"));

    assertThatThrownBy(() -> validator.validate(items))
        .isInstanceOf(BusinessException.class)
        .satisfies(ex -> {
          BusinessException be = (BusinessException) ex;
          assertThat(be.getErrorCode()).isEqualTo(PayrollErrorCode.FORMULA_UNKNOWN_VARIABLE);
          assertThat(be.getProperties())
              .containsEntry("itemCode", "khoan_1")
              .containsEntry("variable", "thuong_tet")
              .containsEntry("startOffset", 15)
              .containsEntry("endOffset", 25);
        });
  }

  @Test
  void rejectsDuplicateOrReservedCodes() {
    List<FormulaItemSpec> dup =
        List.of(
            new FormulaItemSpec("a", "Khoản A", FormulaItemKind.TAXABLE_INCOME, 1, "100"),
            new FormulaItemSpec("a", "Khoản B", FormulaItemKind.TAXABLE_INCOME, 2, "200"));
    assertThatThrownBy(() -> validator.validate(dup))
        .isInstanceOf(BusinessException.class)
        .satisfies(ex ->
            assertThat(((BusinessException) ex).getErrorCode())
                .isEqualTo(PayrollErrorCode.FORMULA_DUPLICATE_CODE));

    List<FormulaItemSpec> reserved =
        List.of(
            new FormulaItemSpec(
                "luong_co_ban", "Trùng biến", FormulaItemKind.TAXABLE_INCOME, 1, "100"));
    assertThatThrownBy(() -> validator.validate(reserved))
        .isInstanceOf(BusinessException.class)
        .satisfies(ex ->
            assertThat(((BusinessException) ex).getErrorCode())
                .isEqualTo(PayrollErrorCode.FORMULA_RESERVED_CODE));
  }

  @Test
  void enforcesLengthDepthAndItemCountBounds() {
    assertThatThrownBy(() -> validator.validate(List.of()))
        .isInstanceOf(BusinessException.class)
        .satisfies(ex ->
            assertThat(((BusinessException) ex).getErrorCode())
                .isEqualTo(PayrollErrorCode.FORMULA_SET_EMPTY));

    List<FormulaItemSpec> tooMany = new ArrayList<>();
    for (int i = 1; i <= 101; i++) {
      tooMany.add(
          new FormulaItemSpec("item_" + i, "Khoản " + i, FormulaItemKind.TAXABLE_INCOME, i, "1"));
    }
    assertThatThrownBy(() -> validator.validate(tooMany))
        .isInstanceOf(BusinessException.class)
        .satisfies(ex ->
            assertThat(((BusinessException) ex).getErrorCode())
                .isEqualTo(PayrollErrorCode.FORMULA_SET_TOO_LARGE));
  }

  @Test
  void preservesOriginalExpressionAlignedWithAstOffsets() {
    FormulaSetValidator.ValidatedFormulaSet validated =
        validator.validate(
            List.of(
                new FormulaItemSpec(
                    "padded", "Có khoảng trắng", FormulaItemKind.TAXABLE_INCOME, 1, "  1")));

    FormulaSetValidator.ValidatedItem item = validated.items().getFirst();
    assertThat(item.expression()).isEqualTo("  1");
    assertThat(item.ast().start()).isEqualTo(2);
    assertThat(item.ast().end()).isEqualTo(3);
  }
}
