package vn.hrmpig.payroll.internal.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * Encrypted JSON breakdown persisted in {@code pay_payslip.detail_payload} (US-34, US-36, BR-03).
 */
public record PayslipDetailPayload(Map<String, BigDecimal> inputs, List<PayslipLineDto> items) {

  /** One evaluated formula line on a payslip. */
  public record PayslipLineDto(
      String code, String name, FormulaItemKind kind, int displayOrder, long amount) {}

  /** Copies collections defensively. */
  public PayslipDetailPayload {
    inputs = inputs == null ? Map.of() : Map.copyOf(inputs);
    items = items == null ? List.of() : List.copyOf(items);
  }
}
