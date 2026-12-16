package vn.hrmpig.payroll.internal.service.formula;

import java.util.ArrayList;
import java.util.List;
import vn.hrmpig.payroll.internal.service.PayrollErrorCode;
import vn.hrmpig.payroll.internal.service.formula.FormulaParser.FormulaParseException;
import vn.hrmpig.payroll.internal.service.formula.FormulaToken.Kind;

/** Tokenizer for payroll formulas, tracking character offsets for error reporting (AC3). */
final class FormulaLexer {

  static final int MAX_TOKENS = 256;

  private final String input;
  private int pos;

  FormulaLexer(String input) {
    this.input = input;
  }

  List<FormulaToken> tokenize() {
    List<FormulaToken> tokens = new ArrayList<>();
    int len = input.length();
    while (pos < len) {
      char c = input.charAt(pos);
      if (Character.isWhitespace(c)) {
        pos++;
        continue;
      }
      tokens.add(nextToken(c));
      if (tokens.size() > MAX_TOKENS) {
        throw new FormulaParseException(
            PayrollErrorCode.FORMULA_SYNTAX_ERROR,
            "Formula exceeds maximum token limit of " + MAX_TOKENS,
            pos,
            pos);
      }
    }
    tokens.add(new FormulaToken(Kind.EOF, "", len, len));
    return tokens;
  }

  private FormulaToken nextToken(char c) {
    if (Character.isDigit(c)) {
      return readNumber();
    }
    if (isIdentStart(c)) {
      return readIdent();
    }
    FormulaToken single = singleCharToken(c);
    if (single != null) {
      return single;
    }
    return twoCharToken(c);
  }

  private FormulaToken singleCharToken(char c) {
    int start = pos;
    Kind kind =
        switch (c) {
          case '+' -> Kind.PLUS;
          case '-' -> Kind.MINUS;
          case '*' -> Kind.STAR;
          case '/' -> Kind.SLASH;
          case '(' -> Kind.LPAREN;
          case ')' -> Kind.RPAREN;
          case ',' -> Kind.COMMA;
          default -> null;
        };
    if (kind == null) {
      return null;
    }
    pos++;
    return new FormulaToken(kind, String.valueOf(c), start, pos);
  }

  private FormulaToken twoCharToken(char c) {
    int start = pos;
    return switch (c) {
      case '>' -> matchChar('=', Kind.GTE, Kind.GT, start);
      case '<' -> readLessToken(start);
      case '=' -> readEqualsToken(start);
      case '!' -> expectSecond('=', Kind.NEQ, start);
      case '&' -> expectSecond('&', Kind.AND, start);
      case '|' -> expectSecond('|', Kind.OR, start);
      default ->
          throw new FormulaParseException(
              PayrollErrorCode.FORMULA_SYNTAX_ERROR,
              "Unexpected character '" + c + "'",
              start,
              start + 1);
    };
  }

  private FormulaToken readLessToken(int start) {
    pos++;
    if (pos < input.length()) {
      char next = input.charAt(pos);
      if (next == '=') {
        pos++;
        return new FormulaToken(Kind.LTE, "<=", start, pos);
      }
      if (next == '>') {
        pos++;
        return new FormulaToken(Kind.NEQ, "<>", start, pos);
      }
    }
    return new FormulaToken(Kind.LT, "<", start, pos);
  }

  private FormulaToken readEqualsToken(int start) {
    pos++;
    if (pos < input.length() && input.charAt(pos) == '=') {
      pos++;
      return new FormulaToken(Kind.EQ, "==", start, pos);
    }
    return new FormulaToken(Kind.EQ, "=", start, pos);
  }

  private FormulaToken matchChar(char expected, Kind ifMatch, Kind ifNot, int start) {
    pos++;
    if (pos < input.length() && input.charAt(pos) == expected) {
      pos++;
      return new FormulaToken(ifMatch, input.substring(start, pos), start, pos);
    }
    return new FormulaToken(ifNot, input.substring(start, pos), start, pos);
  }

  private FormulaToken expectSecond(char expected, Kind kind, int start) {
    pos++;
    if (pos < input.length() && input.charAt(pos) == expected) {
      pos++;
      return new FormulaToken(kind, input.substring(start, pos), start, pos);
    }
    throw new FormulaParseException(
        PayrollErrorCode.FORMULA_SYNTAX_ERROR, "Invalid operator at position " + start, start, pos);
  }

  private FormulaToken readNumber() {
    int start = pos;
    consumeDigits();
    if (pos < input.length() && input.charAt(pos) == '.') {
      pos++;
      if (consumeDigits() == 0) {
        throw new FormulaParseException(
            PayrollErrorCode.FORMULA_SYNTAX_ERROR, "Malformed number", start, pos);
      }
      if (pos < input.length() && input.charAt(pos) == '.') {
        throw new FormulaParseException(
            PayrollErrorCode.FORMULA_SYNTAX_ERROR, "Malformed number", start, pos + 1);
      }
    }
    return new FormulaToken(Kind.NUMBER, input.substring(start, pos), start, pos);
  }

  private int consumeDigits() {
    int count = 0;
    while (pos < input.length() && Character.isDigit(input.charAt(pos))) {
      pos++;
      count++;
    }
    return count;
  }

  private FormulaToken readIdent() {
    int start = pos;
    while (pos < input.length() && isIdentPart(input.charAt(pos))) {
      pos++;
    }
    String text = input.substring(start, pos);
    if ("and".equals(text)) {
      return new FormulaToken(Kind.AND, text, start, pos);
    }
    if ("or".equals(text)) {
      return new FormulaToken(Kind.OR, text, start, pos);
    }
    return new FormulaToken(Kind.IDENT, text, start, pos);
  }

  private static boolean isIdentStart(char c) {
    return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || c == '_';
  }

  private static boolean isIdentPart(char c) {
    return isIdentStart(c) || (c >= '0' && c <= '9');
  }
}
