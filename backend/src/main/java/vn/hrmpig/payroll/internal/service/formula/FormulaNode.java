package vn.hrmpig.payroll.internal.service.formula;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import java.math.BigDecimal;
import java.util.List;

/** JSON-serializable AST node of a payroll formula (ADR-0007). */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
@JsonSubTypes({
  @JsonSubTypes.Type(value = FormulaNode.NumberNode.class, name = "number"),
  @JsonSubTypes.Type(value = FormulaNode.VariableNode.class, name = "var"),
  @JsonSubTypes.Type(value = FormulaNode.UnaryNegNode.class, name = "neg"),
  @JsonSubTypes.Type(value = FormulaNode.BinaryNode.class, name = "binary"),
  @JsonSubTypes.Type(value = FormulaNode.CompareNode.class, name = "compare"),
  @JsonSubTypes.Type(value = FormulaNode.LogicalNode.class, name = "logical"),
  @JsonSubTypes.Type(value = FormulaNode.CallNode.class, name = "call")
})
public sealed interface FormulaNode
    permits FormulaNode.NumberNode,
        FormulaNode.VariableNode,
        FormulaNode.UnaryNegNode,
        FormulaNode.BinaryNode,
        FormulaNode.CompareNode,
        FormulaNode.LogicalNode,
        FormulaNode.CallNode {

  /** Inclusive start character offset in the expression. */
  int start();

  /** Exclusive end character offset in the expression. */
  int end();

  /** Arithmetic binary operator. */
  enum BinaryOp {
    ADD,
    SUB,
    MUL,
    DIV
  }

  /** Comparison operator inside {@code if} conditions. */
  enum CompareOp {
    GT,
    GTE,
    LT,
    LTE,
    EQ,
    NEQ
  }

  /** Logical operator inside {@code if} conditions. */
  enum LogicalOp {
    AND,
    OR
  }

  /** Numeric literal. */
  record NumberNode(BigDecimal value, int start, int end) implements FormulaNode {}

  /** Variable or referenced formula item code. */
  record VariableNode(String name, int start, int end) implements FormulaNode {}

  /** Unary negation. */
  record UnaryNegNode(FormulaNode operand, int start, int end) implements FormulaNode {}

  /** Binary arithmetic expression. */
  record BinaryNode(BinaryOp op, FormulaNode left, FormulaNode right, int start, int end)
      implements FormulaNode {}

  /** Comparison expression inside {@code if}. */
  record CompareNode(CompareOp op, FormulaNode left, FormulaNode right, int start, int end)
      implements FormulaNode {}

  /** Logical conjunction/disjunction inside {@code if}. */
  record LogicalNode(LogicalOp op, FormulaNode left, FormulaNode right, int start, int end)
      implements FormulaNode {}

  /**
   * Allowed built-in function call ({@code min}, {@code max}, {@code round}, {@code if}, {@code
   * pit}).
   */
  record CallNode(String function, List<FormulaNode> args, int start, int end)
      implements FormulaNode {
    /** Copies call arguments. */
    public CallNode {
      args = List.copyOf(args);
    }
  }
}
