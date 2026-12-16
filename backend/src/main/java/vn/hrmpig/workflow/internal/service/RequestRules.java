package vn.hrmpig.workflow.internal.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import vn.hrmpig.shared.text.HtmlSanitizer;
import vn.hrmpig.workflow.WorkdayCalendarPort.Half;
import vn.hrmpig.workflow.internal.entity.FieldType;
import vn.hrmpig.workflow.internal.entity.RequestField;
import vn.hrmpig.workflow.internal.entity.RequestValue;

/**
 * Checks the values of a request against the fields of its type and reads the system fields the
 * leave and timesheet rules need (TASK-028). Pure: no database, no clock.
 */
final class RequestRules {

  private RequestRules() {}

  /**
   * What a request carries once its values are checked.
   *
   * @param values the values to keep, in field order; fields left empty are not kept
   * @param byField the kept values by field id, for conditions
   * @param from first day of the "period" or "date" system field, else {@code null}
   * @param to last day of it, else {@code null}
   * @param days the "days" system field, else {@code null}
   * @param fromHalf the "from_session" system field (TASK-036 AC25), else {@code null}
   * @param toHalf the "to_session" system field, else {@code null}
   */
  record Parsed(
      List<RequestValue> values,
      Map<UUID, String> byField,
      LocalDate from,
      LocalDate to,
      BigDecimal days,
      Half fromHalf,
      Half toHalf) {

    /** True when the request was sent by half day and its days must be counted by the server. */
    boolean bySession() {
      return from != null && (fromHalf != null || toHalf != null);
    }
  }

  /** Session choice labels of the "from_session" / "to_session" fields. */
  static final String MORNING = "Sáng";

  static final String AFTERNOON = "Chiều";

  /**
   * The same values with the "days" field set to {@code days} (TASK-036 AC25: the server counts
   * days by session, whatever was typed).
   */
  static Parsed withDays(Parsed parsed, List<RequestField> fields, BigDecimal days) {
    String text = days.stripTrailingZeros().toPlainString();
    Set<UUID> daysFields = new HashSet<>();
    fields.stream()
        .filter(f -> "days".equals(f.getSystemKey()))
        .forEach(f -> daysFields.add(f.getFieldId()));
    List<RequestValue> values =
        parsed.values().stream()
            .map(v ->
                daysFields.contains(v.getFieldId())
                    ? new RequestValue(v.getFieldId(), v.getLabel(), v.getType(), text)
                    : v)
            .toList();
    Map<UUID, String> byField = new HashMap<>(parsed.byField());
    daysFields.stream().filter(byField::containsKey).forEach(id -> byField.put(id, text));
    return new Parsed(
        values, byField, parsed.from(), parsed.to(), days, parsed.fromHalf(), parsed.toHalf());
  }

  /** Checks and reads the values; throws 422 {@code WORKFLOW_INVALID_VALUE} on invalid input. */
  static Parsed parse(List<RequestField> fields, Map<UUID, String> given) {
    Map<UUID, String> raw = given == null ? Map.of() : given;
    checkKnownFields(fields, raw);
    State state = new State();
    for (RequestField field : fields) {
      String text = raw.get(field.getFieldId());
      parseField(field, valueOf(field, text), state);
    }
    return state.toParsed();
  }

  private static void checkKnownFields(List<RequestField> fields, Map<UUID, String> raw) {
    Set<UUID> known = new HashSet<>();
    fields.forEach(f -> known.add(f.getFieldId()));
    for (UUID id : raw.keySet()) {
      if (!known.contains(id)) {
        throw FieldValueFormats.invalid(id.toString(), "Unknown field");
      }
    }
  }

  /** The trimmed value; a TEXT value is formatted text and is stored cleaned (TASK-062 AC6). */
  private static String valueOf(RequestField field, String text) {
    if (text == null) {
      return "";
    }
    if (field.getType() == FieldType.TEXT) {
      String cleaned = HtmlSanitizer.clean(text);
      return cleaned == null ? "" : cleaned;
    }
    return text.strip();
  }

  private static void parseField(RequestField field, String text, State state) {
    if (field.getType() == FieldType.FILE) {
      if (!text.isEmpty()) {
        throw FieldValueFormats.invalid(field.getLabel(), "Files cannot be attached yet");
      }
      return;
    }
    if (text.isEmpty()) {
      if (field.isRequired()) {
        throw FieldValueFormats.invalid(field.getLabel(), "A value is required");
      }
      return;
    }
    LocalDate[] range = readTypedValue(field, text, state);
    if (range != null && isPeriodKey(field.getSystemKey())) {
      state.from = range[0];
      state.to = range[1];
    }
    state.kept.add(new RequestValue(field.getFieldId(), field.getLabel(), field.getType(), text));
    state.byField.put(field.getFieldId(), text);
  }

  private static LocalDate[] readTypedValue(RequestField field, String text, State state) {
    return switch (field.getType()) {
      case TEXT -> {
        FieldValueFormats.checkText(field, text);
        yield null;
      }
      case SELECT -> {
        FieldValueFormats.checkSelect(field, text);
        readHalf(field.getSystemKey(), text, state);
        yield null;
      }
      case NUMBER -> {
        BigDecimal number = FieldValueFormats.parseNumber(field, text);
        if ("days".equals(field.getSystemKey())) {
          FieldValueFormats.checkDays(field, number);
          state.days = number;
        }
        yield null;
      }
      case DATE -> {
        LocalDate day = FieldValueFormats.parseDate(field, text);
        yield new LocalDate[] {day, day};
      }
      case DATE_RANGE -> FieldValueFormats.parseRange(field, text);
      default -> throw FieldValueFormats.invalid(field.getLabel(), "Unsupported field");
    };
  }

  private static void readHalf(String key, String text, State state) {
    Half half = AFTERNOON.equals(text) ? Half.AFTERNOON : Half.MORNING;
    if ("from_session".equals(key)) {
      state.fromHalf = half;
    } else if ("to_session".equals(key)) {
      state.toHalf = half;
    }
  }

  private static boolean isPeriodKey(String key) {
    return "period".equals(key) || "date".equals(key);
  }

  private static final class State {
    final List<RequestValue> kept = new ArrayList<>();
    final Map<UUID, String> byField = new HashMap<>();
    LocalDate from;
    LocalDate to;
    BigDecimal days;
    Half fromHalf;
    Half toHalf;

    Parsed toParsed() {
      return new Parsed(kept, byField, from, to, days, fromHalf, toHalf);
    }
  }
}
