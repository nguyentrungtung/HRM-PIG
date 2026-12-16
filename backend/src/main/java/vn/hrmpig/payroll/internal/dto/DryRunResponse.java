package vn.hrmpig.payroll.internal.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import vn.hrmpig.payroll.internal.entity.FormulaItemKind;

/** Dry-run response showing evaluated item values and resolved input variables (US-31). */
public record DryRunResponse(
    UUID employeeId,
    String employeeCode,
    String employeeName,
    String month,
    String timesheetStatus,
    List<VariableValueDto> resolvedVariables,
    List<ItemValueDto> items) {

  /** Copies lists. */
  public DryRunResponse {
    resolvedVariables = List.copyOf(resolvedVariables);
    items = List.copyOf(items);
  }

  /**
   * One resolved input variable with its source ({@code ATTENDANCE}, {@code CONFIG}, {@code
   * MANUAL}, {@code DEFAULT}).
   */
  public record VariableValueDto(String code, String label, BigDecimal value, String source) {}

  /** One evaluated formula item with the exact input values it used. */
  public record ItemValueDto(
      String code,
      String name,
      FormulaItemKind kind,
      int displayOrder,
      String expression,
      Map<String, BigDecimal> inputsUsed,
      BigDecimal amount) {
    /** Copies inputsUsed map. */
    public ItemValueDto {
      inputsUsed = Map.copyOf(inputsUsed);
    }
  }
}
