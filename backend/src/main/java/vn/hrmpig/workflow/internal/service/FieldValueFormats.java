package vn.hrmpig.workflow.internal.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Map;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.workflow.internal.entity.RequestField;

/** Parses and validates individual typed field values of a request (TASK-028). */
final class FieldValueFormats {

  private static final int MAX_TEXT = 1000;
  private static final BigDecimal HALF = new BigDecimal("0.5");
  private static final BigDecimal MAX_DAYS = new BigDecimal("366");

  private FieldValueFormats() {}

  static void checkText(RequestField field, String text) {
    if (text.length() > MAX_TEXT) {
      throw invalid(field.getLabel(), "At most " + MAX_TEXT + " characters");
    }
  }

  static void checkSelect(RequestField field, String text) {
    if (!field.getOptions().contains(text)) {
      throw invalid(field.getLabel(), "Not one of the choices");
    }
  }

  static BigDecimal parseNumber(RequestField field, String text) {
    if (text.length() > 30) {
      throw invalid(field.getLabel(), "Number too long");
    }
    try {
      return new BigDecimal(text);
    } catch (NumberFormatException e) {
      throw invalid(field.getLabel(), "Not a number");
    }
  }

  static void checkDays(RequestField field, BigDecimal number) {
    boolean halves = number.remainder(HALF).signum() == 0;
    if (number.signum() <= 0 || !halves || number.compareTo(MAX_DAYS) > 0) {
      throw invalid(field.getLabel(), "Days are counted in halves, above 0 and at most 366");
    }
  }

  static LocalDate parseDate(RequestField field, String text) {
    try {
      return LocalDate.parse(text);
    } catch (DateTimeParseException e) {
      throw invalid(field.getLabel(), "Not a date (yyyy-MM-dd)");
    }
  }

  static LocalDate[] parseRange(RequestField field, String text) {
    String[] parts = text.split("/", -1);
    if (parts.length != 2) {
      throw invalid(field.getLabel(), "Not a date range (yyyy-MM-dd/yyyy-MM-dd)");
    }
    LocalDate from = parseDate(field, parts[0].strip());
    LocalDate to = parseDate(field, parts[1].strip());
    if (to.isBefore(from)) {
      throw invalid(field.getLabel(), "The end is before the start");
    }
    return new LocalDate[] {from, to};
  }

  static BusinessException invalid(String field, String detail) {
    return new BusinessException(
        WorkflowErrorCode.INVALID_VALUE, detail, Map.of("field", field));
  }
}