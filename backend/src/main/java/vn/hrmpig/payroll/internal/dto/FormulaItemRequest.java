package vn.hrmpig.payroll.internal.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import vn.hrmpig.payroll.internal.entity.FormulaItemKind;

/** One payroll formula item submitted by HR (US-30). */
public record FormulaItemRequest(
    @NotBlank @Size(max = 50) String code,
    @NotBlank @Size(max = 150) String name,
    @NotNull FormulaItemKind kind,
    @Min(1) int displayOrder,
    @NotBlank @Size(max = 1000) String expression) {}
