package vn.hrmpig.payroll.internal.dto;

import java.math.BigDecimal;
import java.util.List;

/** Payload of a {@code PIT_BRACKET} progressive income tax table (BR-28, US-32). */
public record PitPayload(List<PitBracketPayload> brackets) {

  /** Copies brackets list. */
  public PitPayload {
    brackets = brackets == null ? List.of() : List.copyOf(brackets);
  }

  /** One progressive PIT bracket: {@code [fromAmount, toAmount)} with {@code ratePct}. */
  public record PitBracketPayload(
      int level, BigDecimal fromAmount, BigDecimal toAmount, BigDecimal ratePct) {}
}
