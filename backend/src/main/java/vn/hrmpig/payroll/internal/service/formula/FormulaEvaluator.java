package vn.hrmpig.payroll.internal.service.formula;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import org.springframework.stereotype.Component;
import vn.hrmpig.payroll.internal.service.PayrollErrorCode;
import vn.hrmpig.payroll.internal.service.formula.FormulaNode.BinaryNode;
import vn.hrmpig.payroll.internal.service.formula.FormulaNode.CallNode;
import vn.hrmpig.payroll.internal.service.formula.FormulaNode.CompareNode;
import vn.hrmpig.payroll.internal.service.formula.FormulaNode.LogicalNode;
import vn.hrmpig.payroll.internal.service.formula.FormulaNode.LogicalOp;
import vn.hrmpig.payroll.internal.service.formula.FormulaNode.NumberNode;
import vn.hrmpig.payroll.internal.service.formula.FormulaNode.UnaryNegNode;
import vn.hrmpig.payroll.internal.service.formula.FormulaNode.VariableNode;
import vn.hrmpig.payroll.internal.service.formula.FormulaSetValidator.ValidatedFormulaSet;
import vn.hrmpig.payroll.internal.service.formula.FormulaSetValidator.ValidatedItem;
import vn.hrmpig.shared.BusinessException;

/**
 * Evaluates a validated payroll formula set in Kahn topological order using {@link BigDecimal}
 * arithmetic with intermediate scale 4 and final VND rounding (ADR-0007).
 */
@Component
public class FormulaEvaluator {

  private static final int INTERMEDIATE_SCALE = 4;

  /** Defensive copy of item inputs used. */
  public record ItemResult(
      String code, BigDecimal rawValue, BigDecimal amount, Map<String, BigDecimal> inputsUsed) {
    /** Copies inputs map. */
    public ItemResult {
      inputsUsed = Map.copyOf(inputsUsed);
    }
  }

  /** Result of evaluating all items in a formula set. */
  public record EvaluationResult(Map<String, ItemResult> byCode) {
    /** Copies result map. */
    public EvaluationResult {
      byCode = Map.copyOf(byCode);
    }
  }

  /** Evaluates every item in {@code formulaSet} using {@code inputs} and {@code pitCalculator}. */
  public EvaluationResult evaluate(
      ValidatedFormulaSet formulaSet,
      Map<String, BigDecimal> inputs,
      UnaryOperator<BigDecimal> pitCalculator) {
    Map<String, ValidatedItem> itemsByCode = new HashMap<>();
    formulaSet.items().forEach(item -> itemsByCode.put(item.code(), item));

    Map<String, BigDecimal> env = new HashMap<>(inputs);
    Map<String, ItemResult> results = new LinkedHashMap<>();

    for (String code : formulaSet.evaluationOrder()) {
      ValidatedItem item = itemsByCode.get(code);
      Map<String, BigDecimal> used = new LinkedHashMap<>();
      BigDecimal raw = evalNumeric(item.ast(), code, env, used, pitCalculator);
      env.put(code, raw);
      BigDecimal rounded = raw.setScale(0, RoundingMode.HALF_UP);
      results.put(code, new ItemResult(code, raw, rounded, used));
    }
    return new EvaluationResult(results);
  }

  private BigDecimal evalNumeric(
      FormulaNode node,
      String itemCode,
      Map<String, BigDecimal> env,
      Map<String, BigDecimal> used,
      UnaryOperator<BigDecimal> pitCalculator) {
    return switch (node) {
      case NumberNode n -> n.value();
      case VariableNode v -> {
        BigDecimal value = env.getOrDefault(v.name(), BigDecimal.ZERO);
        used.put(v.name(), value);
        yield value;
      }
      case UnaryNegNode neg ->
          evalNumeric(neg.operand(), itemCode, env, used, pitCalculator).negate();
      case BinaryNode bin -> evalBinary(bin, itemCode, env, used, pitCalculator);
      case CallNode call -> evalCall(call, itemCode, env, used, pitCalculator);
      case CompareNode ignored ->
          throw new IllegalStateException("Comparison node outside if condition");
      case LogicalNode ignored ->
          throw new IllegalStateException("Logical node outside if condition");
    };
  }

  private BigDecimal evalBinary(
      BinaryNode bin,
      String itemCode,
      Map<String, BigDecimal> env,
      Map<String, BigDecimal> used,
      UnaryOperator<BigDecimal> pitCalculator) {
    BigDecimal left = evalNumeric(bin.left(), itemCode, env, used, pitCalculator);
    BigDecimal right = evalNumeric(bin.right(), itemCode, env, used, pitCalculator);
    return switch (bin.op()) {
      case ADD -> left.add(right);
      case SUB -> left.subtract(right);
      case MUL -> left.multiply(right);
      case DIV -> {
        if (right.compareTo(BigDecimal.ZERO) == 0) {
          throw new BusinessException(
              PayrollErrorCode.DIVISION_BY_ZERO,
              "Division by zero in formula item '" + itemCode + "'",
              Map.of("itemCode", itemCode));
        }
        yield left.divide(right, INTERMEDIATE_SCALE, RoundingMode.HALF_UP);
      }
    };
  }

  private BigDecimal evalCall(
      CallNode call,
      String itemCode,
      Map<String, BigDecimal> env,
      Map<String, BigDecimal> used,
      UnaryOperator<BigDecimal> pitCalculator) {
    List<FormulaNode> args = call.args();
    return switch (call.function()) {
      case "if" -> {
        boolean cond = evalCondition(args.get(0), itemCode, env, used, pitCalculator);
        yield evalNumeric(cond ? args.get(1) : args.get(2), itemCode, env, used, pitCalculator);
      }
      case "min" -> evalMinMax(args, true, itemCode, env, used, pitCalculator);
      case "max" -> evalMinMax(args, false, itemCode, env, used, pitCalculator);
      case "round" -> evalRound(args, itemCode, env, used, pitCalculator);
      case "pit" -> evalPit(args.get(0), itemCode, env, used, pitCalculator);
      default -> throw new IllegalStateException("Unknown function " + call.function());
    };
  }

  private BigDecimal evalMinMax(
      List<FormulaNode> args,
      boolean isMin,
      String itemCode,
      Map<String, BigDecimal> env,
      Map<String, BigDecimal> used,
      UnaryOperator<BigDecimal> pitCalculator) {
    BigDecimal acc = evalNumeric(args.get(0), itemCode, env, used, pitCalculator);
    for (int i = 1; i < args.size(); i++) {
      BigDecimal next = evalNumeric(args.get(i), itemCode, env, used, pitCalculator);
      acc = isMin ? acc.min(next) : acc.max(next);
    }
    return acc;
  }

  private BigDecimal evalRound(
      List<FormulaNode> args,
      String itemCode,
      Map<String, BigDecimal> env,
      Map<String, BigDecimal> used,
      UnaryOperator<BigDecimal> pitCalculator) {
    BigDecimal value = evalNumeric(args.get(0), itemCode, env, used, pitCalculator);
    int scale = args.size() == 2 ? ((NumberNode) args.get(1)).value().intValue() : 0;
    return value.setScale(scale, RoundingMode.HALF_UP);
  }

  private BigDecimal evalPit(
      FormulaNode arg,
      String itemCode,
      Map<String, BigDecimal> env,
      Map<String, BigDecimal> used,
      UnaryOperator<BigDecimal> pitCalculator) {
    BigDecimal taxable = evalNumeric(arg, itemCode, env, used, pitCalculator);
    if (pitCalculator == null) {
      throw new BusinessException(
          PayrollErrorCode.TAX_TABLE_MISSING,
          "Missing effective PIT bracket table",
          Map.of("tableType", "PIT_BRACKET"));
    }
    return pitCalculator.apply(taxable);
  }

  private boolean evalCondition(
      FormulaNode node,
      String itemCode,
      Map<String, BigDecimal> env,
      Map<String, BigDecimal> used,
      UnaryOperator<BigDecimal> pitCalculator) {
    return switch (node) {
      case LogicalNode l ->
          l.op() == LogicalOp.AND
              ? evalCondition(l.left(), itemCode, env, used, pitCalculator)
                  && evalCondition(l.right(), itemCode, env, used, pitCalculator)
              : evalCondition(l.left(), itemCode, env, used, pitCalculator)
                  || evalCondition(l.right(), itemCode, env, used, pitCalculator);
      case CompareNode c -> {
        BigDecimal left = evalNumeric(c.left(), itemCode, env, used, pitCalculator);
        BigDecimal right = evalNumeric(c.right(), itemCode, env, used, pitCalculator);
        int cmp = left.compareTo(right);
        yield switch (c.op()) {
          case GT -> cmp > 0;
          case GTE -> cmp >= 0;
          case LT -> cmp < 0;
          case LTE -> cmp <= 0;
          case EQ -> cmp == 0;
          case NEQ -> cmp != 0;
        };
      }
      default -> throw new IllegalStateException("Expected condition node");
    };
  }
}
