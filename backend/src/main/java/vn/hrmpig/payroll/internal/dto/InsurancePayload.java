package vn.hrmpig.payroll.internal.dto;

import java.math.BigDecimal;
import java.util.List;

/** Payload of an {@code INSURANCE} statutory table (BR-28, US-32). */
public record InsurancePayload(List<InsuranceItemPayload> items) {

  /** Copies items list. */
  public InsurancePayload {
    items = items == null ? List.of() : List.copyOf(items);
  }

  /** One insurance contribution line (employee rate in percent + salary cap in VND). */
  public record InsuranceItemPayload(
      String code, BigDecimal employeeRatePct, BigDecimal capAmount) {}
}
