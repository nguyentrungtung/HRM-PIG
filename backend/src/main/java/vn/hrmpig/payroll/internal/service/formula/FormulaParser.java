package vn.hrmpig.payroll.internal.service.formula;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;
import vn.hrmpig.payroll.internal.service.PayrollErrorCode;
import vn.hrmpig.payroll.internal.service.formula.FormulaNode.BinaryNode;
import vn.hrmpig.payroll.internal.service.formula.FormulaNode.BinaryOp;
import vn.hrmpig.payroll.internal.service.formula.FormulaNode.CallNode;
import vn.hrmpig.payroll.internal.service.formula.FormulaNode.CompareNode;
import vn.hrmpig.payroll.internal.service.formula.FormulaNode.CompareOp;
import vn.hrmpig.payroll.internal.service.formula.FormulaNode.LogicalNode;
import vn.hrmpig.payroll.internal.service.formula.FormulaNode.LogicalOp;
import vn.hrmpig.payroll.internal.service.formula.FormulaNode.NumberNode;
import vn.hrmpig.payroll.internal.service.formula.FormulaNode.UnaryNegNode;
import vn.hrmpig.payroll.internal.service.formula.FormulaNode.VariableNode;
import vn.hrmpig.payroll.internal.service.formula.FormulaToken.Kind;

/** Recursive-descent parser for restricted payroll expressions (BR-26, ADR-0007). */
@Component
public class FormulaParser {

  public static final int MAX_EXPRESSION_LENGTH = 1000;
  public static final int MAX_AST_DEPTH = 32;
  private static final int MAX_ROUND_SCALE = 4;

  /** Parse failure carrying exact character offsets. */
  public static final class FormulaParseException extends RuntimeException {
    private static final long serialVersionUID = 1L;
    private final PayrollErrorCode errorCode;
    private final int start;
    private final int end;
    private final String token;

    FormulaParseException(PayrollErrorCode errorCode, String message, int start, int end) {
      this(errorCode, message, start, end, null);
    }

    FormulaParseException(
        PayrollErrorCode errorCode, String message, int start, int end, String token) {
      super(message);
      this.errorCode = errorCode;
      this.start = start;
      this.end = end;
      this.token = token;
    }

    /** Machine-readable payroll error code. */
    public PayrollErrorCode errorCode() {
      return errorCode;
    }

    /** Inclusive start character offset of the offending token. */
    public int start() {
      return start;
    }

    /** Exclusive end character offset of the offending token. */
    public int end() {
      return end;
    }

    /** Offending token text, when available. */
    public String token() {
      return token;
    }
  }

  /** Parses {@code expression} into a bounded AST or throws {@link FormulaParseException}. */
  public FormulaNode parse(String expression) {
    if (expression == null || expression.isBlank()) {
      throw new FormulaParseException(
          PayrollErrorCode.FORMULA_SYNTAX_ERROR, "Formula expression must not be blank", 0, 0);
    }
    if (expression.length() > MAX_EXPRESSION_LENGTH) {
      throw new FormulaParseException(
          PayrollErrorCode.FORMULA_SYNTAX_ERROR,
          "Formula expression exceeds " + MAX_EXPRESSION_LENGTH + " characters",
          MAX_EXPRESSION_LENGTH,
          expression.length());
    }
    List<FormulaToken> tokens = new FormulaLexer(expression).tokenize();
    Cursor cursor = new Cursor(tokens);
    FormulaNode root = cursor.parseNumeric(1);
    if (cursor.peek().kind() != Kind.EOF) {
      FormulaToken extra = cursor.peek();
      throw new FormulaParseException(
          PayrollErrorCode.FORMULA_SYNTAX_ERROR,
          "Unexpected token '" + extra.text() + "'",
          extra.start(),
          extra.end(),
          extra.text());
    }
    return root;
  }

  private static final class Cursor {
    private final List<FormulaToken> tokens;
    private int index;

    Cursor(List<FormulaToken> tokens) {
      this.tokens = tokens;
    }

    FormulaToken peek() {
      return tokens.get(index);
    }

    FormulaToken consume() {
      return tokens.get(index++);
    }

    FormulaNode parseNumeric(int depth) {
      checkDepth(depth);
      FormulaNode left = parseMulDiv(depth);
      while (peek().kind() == Kind.PLUS || peek().kind() == Kind.MINUS) {
        FormulaToken opTok = consume();
        FormulaNode right = parseMulDiv(depth);
        BinaryOp op = opTok.kind() == Kind.PLUS ? BinaryOp.ADD : BinaryOp.SUB;
        left = new BinaryNode(op, left, right, left.start(), right.end());
      }
      return left;
    }

    private FormulaNode parseMulDiv(int depth) {
      FormulaNode left = parseUnary(depth);
      while (peek().kind() == Kind.STAR || peek().kind() == Kind.SLASH) {
        FormulaToken opTok = consume();
        FormulaNode right = parseUnary(depth);
        BinaryOp op = opTok.kind() == Kind.STAR ? BinaryOp.MUL : BinaryOp.DIV;
        left = new BinaryNode(op, left, right, left.start(), right.end());
      }
      return left;
    }

    private FormulaNode parseUnary(int depth) {
      checkDepth(depth);
      if (peek().kind() == Kind.MINUS) {
        FormulaToken minus = consume();
        FormulaNode operand = parseUnary(depth + 1);
        return new UnaryNegNode(operand, minus.start(), operand.end());
      }
      return parsePrimary(depth);
    }

    private FormulaNode parsePrimary(int depth) {
      checkDepth(depth);
      FormulaToken tok = peek();
      return switch (tok.kind()) {
        case NUMBER -> {
          consume();
          yield new NumberNode(new BigDecimal(tok.text()), tok.start(), tok.end());
        }
        case IDENT -> parseIdentifierOrCall(depth);
        case LPAREN -> {
          consume();
          FormulaNode inner = parseNumeric(depth + 1);
          expect(Kind.RPAREN, "Expected ')'");
          yield inner;
        }
        default ->
            throw new FormulaParseException(
                PayrollErrorCode.FORMULA_SYNTAX_ERROR,
                "Expected number, variable, or '('",
                tok.start(),
                tok.end(),
                tok.text());
      };
    }

    private FormulaNode parseIdentifierOrCall(int depth) {
      FormulaToken ident = consume();
      if (peek().kind() != Kind.LPAREN) {
        return new VariableNode(ident.text(), ident.start(), ident.end());
      }
      consume(); // '('
      String fn = ident.text();
      if ("if".equals(fn)) {
        return parseIfCall(ident, depth);
      }
      List<FormulaNode> args = parseNumericArgList(ident, depth);
      FormulaToken close = expect(Kind.RPAREN, "Expected ')'");
      validateCall(fn, args, ident, close);
      return new CallNode(fn, args, ident.start(), close.end());
    }

    private FormulaNode parseIfCall(FormulaToken ident, int depth) {
      FormulaNode cond = parseOrCond(depth + 1);
      expect(Kind.COMMA, "Expected ',' after if condition");
      FormulaNode whenTrue = parseNumeric(depth + 1);
      expect(Kind.COMMA, "Expected ',' after if true branch");
      FormulaNode whenFalse = parseNumeric(depth + 1);
      FormulaToken close = expect(Kind.RPAREN, "Expected ')' after if");
      return new CallNode("if", List.of(cond, whenTrue, whenFalse), ident.start(), close.end());
    }

    private List<FormulaNode> parseNumericArgList(FormulaToken ident, int depth) {
      if (peek().kind() == Kind.RPAREN) {
        throw new FormulaParseException(
            PayrollErrorCode.FORMULA_SYNTAX_ERROR,
            "Function '" + ident.text() + "' requires arguments",
            ident.start(),
            peek().end());
      }
      List<FormulaNode> args = new ArrayList<>();
      args.add(parseNumeric(depth + 1));
      while (peek().kind() == Kind.COMMA) {
        consume();
        args.add(parseNumeric(depth + 1));
      }
      return args;
    }

    private FormulaNode parseOrCond(int depth) {
      checkDepth(depth);
      FormulaNode left = parseAndCond(depth);
      while (peek().kind() == Kind.OR) {
        consume();
        FormulaNode right = parseAndCond(depth);
        left = new LogicalNode(LogicalOp.OR, left, right, left.start(), right.end());
      }
      return left;
    }

    private FormulaNode parseAndCond(int depth) {
      FormulaNode left = parseCmpCond(depth);
      while (peek().kind() == Kind.AND) {
        consume();
        FormulaNode right = parseCmpCond(depth);
        left = new LogicalNode(LogicalOp.AND, left, right, left.start(), right.end());
      }
      return left;
    }

    private FormulaNode parseCmpCond(int depth) {
      checkDepth(depth);
      if (peek().kind() == Kind.LPAREN) {
        int saved = index;
        consume();
        try {
          FormulaNode nested = parseOrCond(depth + 1);
          if (peek().kind() == Kind.RPAREN) {
            consume();
            return nested;
          }
        } catch (FormulaParseException ignored) {
          // Fall through: the '(' started a numeric sub-expression in a comparison, e.g. (a + b) >
          // 0
        }
        index = saved;
      }
      FormulaNode left = parseNumeric(depth + 1);
      FormulaToken opTok = peek();
      CompareOp op = compareOp(opTok.kind());
      if (op == null) {
        throw new FormulaParseException(
            PayrollErrorCode.FORMULA_SYNTAX_ERROR,
            "Expected comparison operator in condition",
            opTok.start(),
            opTok.end(),
            opTok.text());
      }
      consume();
      FormulaNode right = parseNumeric(depth + 1);
      return new CompareNode(op, left, right, left.start(), right.end());
    }

    private static CompareOp compareOp(Kind kind) {
      return switch (kind) {
        case GT -> CompareOp.GT;
        case GTE -> CompareOp.GTE;
        case LT -> CompareOp.LT;
        case LTE -> CompareOp.LTE;
        case EQ -> CompareOp.EQ;
        case NEQ -> CompareOp.NEQ;
        default -> null;
      };
    }

    private void validateCall(
        String fn, List<FormulaNode> args, FormulaToken ident, FormulaToken close) {
      switch (fn) {
        case "min", "max" ->
            requireArgs(args.size() >= 2, fn + " requires at least 2 arguments", fn, ident, close);
        case "round" -> validateRound(args, ident, close);
        case "pit" ->
            requireArgs(args.size() == 1, "pit requires exactly 1 argument", fn, ident, close);
        default ->
            throw new FormulaParseException(
                PayrollErrorCode.FORMULA_UNKNOWN_FUNCTION,
                "Unknown function '" + fn + "'",
                ident.start(),
                ident.end(),
                fn);
      }
    }

    private static void requireArgs(
        boolean valid, String message, String fn, FormulaToken ident, FormulaToken close) {
      if (!valid) {
        throw new FormulaParseException(
            PayrollErrorCode.FORMULA_SYNTAX_ERROR, message, ident.start(), close.end(), fn);
      }
    }

    private void validateRound(List<FormulaNode> args, FormulaToken ident, FormulaToken close) {
      requireArgs(
          args.size() == 1 || args.size() == 2,
          "round requires 1 or 2 arguments",
          "round",
          ident,
          close);
      if (args.size() == 2 && !isValidRoundScale(args.get(1))) {
        FormulaNode scaleNode = args.get(1);
        throw new FormulaParseException(
            PayrollErrorCode.FORMULA_SYNTAX_ERROR,
            "round scale must be an integer between 0 and " + MAX_ROUND_SCALE,
            scaleNode.start(),
            scaleNode.end());
      }
    }

    private static boolean isValidRoundScale(FormulaNode scaleNode) {
      if (!(scaleNode instanceof NumberNode(BigDecimal val, int s, int e))) {
        return false;
      }
      if (val.stripTrailingZeros().scale() > 0) {
        return false;
      }
      int scale = val.intValue();
      return scale >= 0 && scale <= MAX_ROUND_SCALE;
    }

    private FormulaToken expect(Kind expected, String message) {
      FormulaToken tok = peek();
      if (tok.kind() != expected) {
        throw new FormulaParseException(
            PayrollErrorCode.FORMULA_SYNTAX_ERROR, message, tok.start(), tok.end(), tok.text());
      }
      return consume();
    }

    private void checkDepth(int depth) {
      if (depth > MAX_AST_DEPTH) {
        FormulaToken tok = peek();
        throw new FormulaParseException(
            PayrollErrorCode.FORMULA_SYNTAX_ERROR,
            "Formula nesting exceeds max depth of " + MAX_AST_DEPTH,
            tok.start(),
            tok.end());
      }
    }
  }
}
