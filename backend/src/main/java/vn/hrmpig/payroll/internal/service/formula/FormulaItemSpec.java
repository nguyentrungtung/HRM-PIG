package vn.hrmpig.payroll.internal.service.formula;

import vn.hrmpig.payroll.internal.entity.FormulaItemKind;

/** Input specification for one payroll formula item (US-30). */
public record FormulaItemSpec(
    String code, String name, FormulaItemKind kind, int displayOrder, String expression) {}
