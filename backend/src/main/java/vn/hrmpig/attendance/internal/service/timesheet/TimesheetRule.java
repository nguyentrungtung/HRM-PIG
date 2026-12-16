package vn.hrmpig.attendance.internal.service.timesheet;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A company's parameters for computing the timesheet (TASK-036 §3 B), instead of editable queries.
 *
 * @param lateBuckets ascending thresholds in minutes: {@code [10]} splits late arrivals into "under
 *     10" and "10 or more" (AC11)
 * @param lateStayFromMinutes staying after the shift counts only from this many minutes (AC12)
 * @param loseSessionAfterMinutes late or early by more than this loses the session; {@code null} =
 *     off (Q15, AC27)
 * @param explainWindowDays days employees have to explain after the draft is published (Q9)
 * @param overtime overtime rates in percent (Q8)
 * @param standardDays how the monthly standard units are found (AC39)
 * @param symbols the company's own symbols by code, over {@link #DEFAULT_SYMBOLS}
 */
public record TimesheetRule(
    List<Integer> lateBuckets,
    int lateStayFromMinutes,
    Integer loseSessionAfterMinutes,
    int explainWindowDays,
    OvertimeRates overtime,
    StandardDays standardDays,
    Map<String, String> symbols) {

  /** Symbol codes that are not an {@link AbsenceKind}. */
  public static final String WORK = "WORK";

  /** Absent without a request. */
  public static final String ABSENT = "ABSENT";

  /** Public holiday. */
  public static final String HOLIDAY = "HOLIDAY";

  /** Weekly day off of the shift. */
  public static final String WEEKLY_OFF = "WEEKLY_OFF";

  /** Before the hire date or after the termination date. */
  public static final String OUTSIDE = "OUTSIDE";

  /** Arrival punch without departure. */
  public static final String MISSING_OUT = "MISSING_OUT";

  /** Departure punch without arrival. */
  public static final String MISSING_IN = "MISSING_IN";

  /** Every code with its default symbol, in legend order. */
  public static final Map<String, String> DEFAULT_SYMBOLS = defaultSymbols();

  /**
   * Overtime pay in percent of a normal hour (Labour Code 2019 art. 98).
   *
   * @param weekday on a normal workday
   * @param weeklyOff on a weekly day off
   * @param holiday on a public holiday
   */
  public record OvertimeRates(int weekday, int weeklyOff, int holiday) {}

  /**
   * How the monthly standard units are found (AC39).
   *
   * @param fixed {@code null} = from the shift calendar; otherwise this many units every month
   */
  public record StandardDays(BigDecimal fixed) {

    /** From the shift calendar. */
    public static final StandardDays SHIFT_CALENDAR = new StandardDays(null);
  }

  /** Copies and checks the collections. */
  public TimesheetRule {
    lateBuckets = lateBuckets == null ? List.of() : lateBuckets.stream().sorted().toList();
    symbols = symbols == null ? Map.of() : Map.copyOf(symbols);
    overtime = overtime == null ? new OvertimeRates(150, 200, 300) : overtime;
    standardDays = standardDays == null ? StandardDays.SHIFT_CALENDAR : standardDays;
  }

  /** The rule of a company that never saved its own. */
  public static TimesheetRule defaults() {
    return new TimesheetRule(
        List.of(10),
        0,
        null,
        3,
        new OvertimeRates(150, 200, 300),
        StandardDays.SHIFT_CALENDAR,
        Map.of());
  }

  /** A copy with {@code minutes} as the lose-a-session threshold. */
  public TimesheetRule withLoseSessionAfterMinutes(Integer minutes) {
    return new TimesheetRule(
        lateBuckets,
        lateStayFromMinutes,
        minutes,
        explainWindowDays,
        overtime,
        standardDays,
        symbols);
  }

  /** A copy with the company's own symbols. */
  public TimesheetRule withSymbols(Map<String, String> own) {
    return new TimesheetRule(
        lateBuckets,
        lateStayFromMinutes,
        loseSessionAfterMinutes,
        explainWindowDays,
        overtime,
        standardDays,
        own);
  }

  /** The symbol shown for {@code code}. */
  public String symbol(String code) {
    String own = symbols.get(code);
    return own != null && !own.isBlank() ? own : DEFAULT_SYMBOLS.getOrDefault(code, code);
  }

  /** Every code with the symbol the company shows for it, for the legend (AC19, AC22). */
  public Map<String, String> legend() {
    Map<String, String> legend = new LinkedHashMap<>();
    DEFAULT_SYMBOLS.keySet().forEach(code -> legend.put(code, symbol(code)));
    return legend;
  }

  /** The bucket of {@code lateMinutes}: how many thresholds it reaches; {@code -1} when 0. */
  public int lateBucket(int lateMinutes) {
    if (lateMinutes <= 0) {
      return -1;
    }
    return (int) lateBuckets.stream().filter(limit -> lateMinutes >= limit).count();
  }

  private static Map<String, String> defaultSymbols() {
    Map<String, String> symbols = new LinkedHashMap<>();
    symbols.put(WORK, "X");
    symbols.put(ABSENT, "V");
    symbols.put(MISSING_OUT, "KR");
    symbols.put(MISSING_IN, "KV");
    symbols.put(HOLIDAY, "L");
    symbols.put(WEEKLY_OFF, "NT");
    symbols.put(OUTSIDE, "—");
    for (AbsenceKind kind : AbsenceKind.values()) {
      symbols.put(kind.name(), kind.defaultSymbol());
    }
    return Collections.unmodifiableMap(symbols);
  }
}
