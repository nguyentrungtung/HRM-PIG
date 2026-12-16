package vn.hrmpig.payroll.internal.service.formula;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import vn.hrmpig.payroll.internal.service.PayrollErrorCode;
import vn.hrmpig.payroll.internal.service.formula.FormulaNode.BinaryNode;
import vn.hrmpig.payroll.internal.service.formula.FormulaNode.BinaryOp;
import vn.hrmpig.payroll.internal.service.formula.FormulaNode.CallNode;
import vn.hrmpig.payroll.internal.service.formula.FormulaNode.NumberNode;
import vn.hrmpig.payroll.internal.service.formula.FormulaNode.VariableNode;
import vn.hrmpig.payroll.internal.service.formula.FormulaParser.FormulaParseException;

/** Unit tests for {@link FormulaParser} and {@link FormulaLexer} (TC-08, TC-10, TC-11). */
class FormulaParserTest {

  private final FormulaParser parser = new FormulaParser();

  @Test
  void parsesOperatorPrecedenceAndParentheses() {
    FormulaNode node = parser.parse("luong_co_ban / cong_chuan * cong_thuc_te + 500000");
    assertThat(node).isInstanceOf(BinaryNode.class);
    BinaryNode add = (BinaryNode) node;
    assertThat(add.op()).isEqualTo(BinaryOp.ADD);
    assertThat(add.right()).isInstanceOf(NumberNode.class);
    assertThat(((NumberNode) add.right()).value()).isEqualByComparingTo(new BigDecimal("500000"));
    assertThat(add.left()).isInstanceOf(BinaryNode.class);
    BinaryNode mul = (BinaryNode) add.left();
    assertThat(mul.op()).isEqualTo(BinaryOp.MUL);
    assertThat(mul.left()).isInstanceOf(BinaryNode.class);
    assertThat(((BinaryNode) mul.left()).op()).isEqualTo(BinaryOp.DIV);
  }

  @Test
  void parsesAllowedFunctionsAndIfCondition() {
    FormulaNode node = parser.parse("if(cong_thuc_te >= 20 && thuong > 0, round(min(a, b), 2), 0)");
    assertThat(node).isInstanceOf(CallNode.class);
    CallNode ifCall = (CallNode) node;
    assertThat(ifCall.function()).isEqualTo("if");
    assertThat(ifCall.args()).hasSize(3);
  }

  @Test
  void recordsExactTokenOffsetsForVariables() {
    String expr = "luong_co_ban + thuong_tet";
    FormulaNode node = parser.parse(expr);
    BinaryNode add = (BinaryNode) node;
    VariableNode unknown = (VariableNode) add.right();
    assertThat(unknown.name()).isEqualTo("thuong_tet");
    assertThat(unknown.start()).isEqualTo(15);
    assertThat(unknown.end()).isEqualTo(25);
    assertThat(expr.substring(unknown.start(), unknown.end())).isEqualTo("thuong_tet");
  }

  @Test
  void rejectsSyntaxErrorsUnknownFunctionsAndBadArity() {
    assertThatThrownBy(() -> parser.parse("luong_co_ban + * 2"))
        .isInstanceOf(FormulaParseException.class)
        .satisfies(ex ->
            assertThat(((FormulaParseException) ex).errorCode())
                .isEqualTo(PayrollErrorCode.FORMULA_SYNTAX_ERROR));

    assertThatThrownBy(() -> parser.parse("eval(1)"))
        .isInstanceOf(FormulaParseException.class)
        .satisfies(ex ->
            assertThat(((FormulaParseException) ex).errorCode())
                .isEqualTo(PayrollErrorCode.FORMULA_UNKNOWN_FUNCTION));

    assertThatThrownBy(() -> parser.parse("if(cong_thuc_te > 0, 1)"))
        .isInstanceOf(FormulaParseException.class)
        .satisfies(ex ->
            assertThat(((FormulaParseException) ex).errorCode())
                .isEqualTo(PayrollErrorCode.FORMULA_SYNTAX_ERROR));

    assertThatThrownBy(() -> parser.parse("round(luong_co_ban, 5)"))
        .isInstanceOf(FormulaParseException.class)
        .satisfies(ex ->
            assertThat(((FormulaParseException) ex).errorCode())
                .isEqualTo(PayrollErrorCode.FORMULA_SYNTAX_ERROR));
  }

  @Test
  void enforcesExpressionLengthAndAstDepthBounds() {
    String tooLong = "1" + " + 1".repeat(300);
    assertThatThrownBy(() -> parser.parse(tooLong))
        .isInstanceOf(FormulaParseException.class)
        .satisfies(ex ->
            assertThat(((FormulaParseException) ex).errorCode())
                .isEqualTo(PayrollErrorCode.FORMULA_SYNTAX_ERROR));

    String deep = "(".repeat(33) + "1" + ")".repeat(33);
    assertThatThrownBy(() -> parser.parse(deep))
        .isInstanceOf(FormulaParseException.class)
        .satisfies(ex ->
            assertThat(((FormulaParseException) ex).errorCode())
                .isEqualTo(PayrollErrorCode.FORMULA_SYNTAX_ERROR));
  }
}
