package vn.hrmpig.payroll.internal.dto;

/** Allowed system variable metadata returned to the Formula Editor (US-30). */
public record SystemVariableResponse(
    String code, String label, Group group, ValueKind valueKind, String description) {

  /** Category of a system variable. */
  public enum Group {
    SALARY,
    ATTENDANCE,
    CONFIG
  }

  /** Value unit hint for UI formatting. */
  public enum ValueKind {
    MONEY,
    NUMBER,
    RATE
  }
}
