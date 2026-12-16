package vn.hrmpig.payroll.internal.service.formula;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;
import vn.hrmpig.payroll.internal.entity.FormulaItemKind;

/**
 * Property test per ADR-0007 (TC-09): every randomly generated valid AST tree evaluates with {@link
 * BigDecimal} without throwing an exception.
 */
class FormulaPropertyTest {

  private static final List<String> VARS = List.of("luong_co_ban", "cong_chuan", "cong_thuc_te");

  private final FormulaSetValidator validator = new FormulaSetValidator(new FormulaParser());
  private final FormulaEvaluator evaluator = new FormulaEvaluator();

  @Test
  void validGeneratedAstTreesNeverThrow() {
    Random random = new Random(20261216L);
    for (int i = 0; i < 250; i++) {
      String expr = randomExpr(random, 0, 5);
      FormulaSetValidator.ValidatedFormulaSet validated =
          validator.validate(
              List.of(
                  new FormulaItemSpec(
                      "prop_" + i, "Prop " + i, FormulaItemKind.TAXABLE_INCOME, 1, expr)));
      Map<String, BigDecimal> inputs =
          Map.of(
              "luong_co_ban", BigDecimal.valueOf(random.nextInt(1_000_000, 50_000_000)),
              "cong_chuan", BigDecimal.valueOf(random.nextInt(20, 27)),
              "cong_thuc_te", BigDecimal.valueOf(random.nextInt(0, 27)));
      FormulaEvaluator.EvaluationResult result =
          evaluator.evaluate(validated, inputs, x -> x.multiply(new BigDecimal("0.1")));
      assertThat(result.byCode().get("prop_" + i).amount()).isNotNull();
    }
  }

  private static String randomExpr(Random rng, int depth, int maxDepth) {
    if (depth >= maxDepth) {
      return rng.nextBoolean()
          ? VARS.get(rng.nextInt(VARS.size()))
          : String.valueOf(rng.nextInt(1, 5000));
    }
    return switch (rng.nextInt(6)) {
      case 0 ->
          "("
              + randomExpr(rng, depth + 1, maxDepth)
              + " + "
              + randomExpr(rng, depth + 1, maxDepth)
              + ")";
      case 1 ->
          "("
              + randomExpr(rng, depth + 1, maxDepth)
              + " - "
              + randomExpr(rng, depth + 1, maxDepth)
              + ")";
      case 2 ->
          "("
              + randomExpr(rng, depth + 1, maxDepth)
              + " * "
              + randomExpr(rng, depth + 1, maxDepth)
              + ")";
      case 3 ->
          "min("
              + randomExpr(rng, depth + 1, maxDepth)
              + ", "
              + randomExpr(rng, depth + 1, maxDepth)
              + ")";
      case 4 -> "round(" + randomExpr(rng, depth + 1, maxDepth) + ", " + rng.nextInt(0, 3) + ")";
      default ->
          "if("
              + VARS.get(rng.nextInt(VARS.size()))
              + " >= 1, "
              + randomExpr(rng, depth + 1, maxDepth)
              + " / cong_chuan, "
              + randomExpr(rng, depth + 1, maxDepth)
              + ")";
    };
  }
}
