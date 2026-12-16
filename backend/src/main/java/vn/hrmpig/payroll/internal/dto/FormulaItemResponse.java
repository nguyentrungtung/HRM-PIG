package vn.hrmpig.payroll.internal.dto;

import vn.hrmpig.payroll.internal.entity.FormulaItemKind;

/** Stored payroll formula item with its parsed AST tree (ADR-0007). */
public record FormulaItemResponse(
    String code,
    String name,
    FormulaItemKind kind,
    int displayOrder,
    String expression,
    FormulaNode ast) {}
