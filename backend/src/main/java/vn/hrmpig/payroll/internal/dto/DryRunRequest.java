package vn.hrmpig.payroll.internal.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Dry-run request evaluating either a saved formula set or unsaved draft items (US-31). */
public record DryRunRequest(
    @NotNull UUID employeeId,
    @NotBlank @Pattern(regexp = "^\\d{4}-(0[1-9]|1[0-2])$") String month,
    UUID formulaSetId,
    List<@NotNull @Valid FormulaItemRequest> items,
    Map<String, BigDecimal> variableOverrides) {}
