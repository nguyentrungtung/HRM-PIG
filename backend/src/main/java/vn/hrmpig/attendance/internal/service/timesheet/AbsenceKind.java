package vn.hrmpig.attendance.internal.service.timesheet;

import java.util.Optional;

/**
 * Why an employee is away on an approved request, with its default timesheet symbol and how it is
 * paid (TASK-036 AC14, AC40, Q17).
 */
public enum AbsenceKind {
  ANNUAL("P", Pay.PAID),
  UNPAID("KL", Pay.UNPAID),
  BUSINESS_TRIP("CT", Pay.PAID),
  SICK("Ô", Pay.INSURANCE),
  CHILD_SICK("CÔ", Pay.INSURANCE),
  MATERNITY("TS", Pay.INSURANCE),
  PRENATAL("KT", Pay.INSURANCE),
  RECOVERY("DS", Pay.INSURANCE),
  MARRIAGE("H", Pay.PAID),
  CHILD_MARRIAGE("HC", Pay.PAID),
  FUNERAL("T", Pay.PAID),
  /** Older "Hiếu hỷ" requests and unknown statutory kinds: paid personal leave. */
  PERSONAL_PAID("R", Pay.PAID);

  /** Who pays for the day: the company, nobody, or social insurance. */
  public enum Pay {
    PAID,
    UNPAID,
    INSURANCE
  }

  private final String defaultSymbol;
  private final Pay pay;

  AbsenceKind(String defaultSymbol, Pay pay) {
    this.defaultSymbol = defaultSymbol;
    this.pay = pay;
  }

  /** Symbol used when the company did not set its own. */
  public String defaultSymbol() {
    return defaultSymbol;
  }

  /** Who pays for the day. */
  public Pay pay() {
    return pay;
  }

  /** The kind named {@code name}, if any. */
  public static Optional<AbsenceKind> byName(String name) {
    for (AbsenceKind kind : values()) {
      if (kind.name().equals(name)) {
        return Optional.of(kind);
      }
    }
    return Optional.empty();
  }
}
