package vn.hrmpig.payroll.internal.service.formula;

/** One lexical token of a payroll expression with exact character offsets. */
record FormulaToken(Kind kind, String text, int start, int end) {

  enum Kind {
    NUMBER,
    IDENT,
    PLUS,
    MINUS,
    STAR,
    SLASH,
    LPAREN,
    RPAREN,
    COMMA,
    GT,
    GTE,
    LT,
    LTE,
    EQ,
    NEQ,
    AND,
    OR,
    EOF
  }
}
