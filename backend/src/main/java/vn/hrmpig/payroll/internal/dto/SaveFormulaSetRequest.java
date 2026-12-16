package vn.hrmpig.payroll.internal.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/** Request to save a new immutable version of a company's formula set (US-30). */
public record SaveFormulaSetRequest(
    Integer expectedVersionNumber,
    @Size(max = 500) String note,
    @NotEmpty @Size(max = 100) List<@NotNull @Valid FormulaItemRequest> items) {}
