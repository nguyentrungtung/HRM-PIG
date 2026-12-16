package vn.hrmpig.calendar.internal.service;

/** Small text helpers of the calendar module. */
final class Texts {

  private Texts() {}

  /** Strips {@code value}; blank becomes {@code null}. */
  static String trimToNull(String value) {
    if (value == null) {
      return null;
    }
    String stripped = value.strip();
    return stripped.isEmpty() ? null : stripped;
  }
}
