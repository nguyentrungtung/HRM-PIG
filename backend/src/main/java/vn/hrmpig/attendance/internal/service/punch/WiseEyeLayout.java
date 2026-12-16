package vn.hrmpig.attendance.internal.service.punch;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import vn.hrmpig.attendance.internal.service.AttendanceErrorCode;
import vn.hrmpig.shared.BusinessException;

/**
 * Where things are in a Wise Eye On 39 statement (TASK-036 AC7, AC8): the period line, the header
 * row with "Mã nhân viên", the day columns and the machine-total columns found by their labels.
 *
 * @param from first day of the period
 * @param to last day of the period
 * @param headerRow 0-based index of the header row
 * @param dayCols column of each day, in order
 * @param totalCols column of each machine total by key
 */
record WiseEyeLayout(
    LocalDate from,
    LocalDate to,
    int headerRow,
    List<Integer> dayCols,
    Map<String, Integer> totalCols) {

  static final Pattern PERIOD =
      Pattern.compile("Từ ngày\\s+(\\d{2}/\\d{2}/\\d{4})\\s+đến ngày\\s+(\\d{2}/\\d{2}/\\d{4})");
  static final DateTimeFormatter DMY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
  static final int CODE_COL = 1;
  static final int KIND_COL = 3;
  private static final String CODE_HEADER = "mã nhân viên";
  private static final int MAX_HEADER_SCAN = 30;

  /** Machine totals and the keys they are stored under, by header label and sub-label. */
  private static final List<String[]> TOTALS =
      List.of(
          new String[] {"ngày công", "NT", "workDaysNormal"},
          new String[] {"ngày công", "CT", "workDaysWeekend"},
          new String[] {"giờ công", "NT", "workHoursNormal"},
          new String[] {"giờ công", "CT", "workHoursWeekend"},
          new String[] {"vào trễ", "Lần", "lateCount"},
          new String[] {"vào trễ", "Phút", "lateMinutes"},
          new String[] {"ra sớm", "Lần", "earlyCount"},
          new String[] {"ra sớm", "Phút", "earlyMinutes"},
          new String[] {"tăng ca", "TC1", "overtime1"},
          new String[] {"tăng ca", "TC2", "overtime2"},
          new String[] {"tăng ca", "TC3", "overtime3"},
          new String[] {"vắng kp", "", "absentUnpaid"},
          new String[] {"ngày nghỉ", "OM", "sickDays"},
          new String[] {"ngày nghỉ", "TS", "maternityDays"},
          new String[] {"ngày nghỉ", "R", "personalPaidDays"});

  /** Finds the layout of {@code sheet}, or says why it is not a Wise Eye statement. */
  static WiseEyeLayout find(Sheet sheet, DataFormatter fmt) {
    LocalDate[] period = findPeriod(sheet, fmt);
    for (int r = 0; r <= Math.min(sheet.getLastRowNum(), MAX_HEADER_SCAN); r++) {
      Row row = sheet.getRow(r);
      if (row != null && CODE_HEADER.equalsIgnoreCase(text(row, CODE_COL, fmt))) {
        return layoutOf(period, row, sheet.getRow(r + 1), fmt);
      }
    }
    throw notWiseEye("Missing the header row \"Mã nhân viên\"");
  }

  /** The machine totals of an employee's "Vào" row. */
  Map<String, BigDecimal> totalsOf(Row row) {
    Map<String, BigDecimal> values = new LinkedHashMap<>();
    totalCols.forEach((key, col) -> {
      Cell cell = row.getCell(col);
      if (cell != null && cell.getCellType() == CellType.NUMERIC) {
        values.put(key, plain(cell.getNumericCellValue()));
      }
    });
    return values;
  }

  private static LocalDate[] findPeriod(Sheet sheet, DataFormatter fmt) {
    for (int r = 0; r <= Math.min(sheet.getLastRowNum(), MAX_HEADER_SCAN); r++) {
      Matcher m = PERIOD.matcher(text(sheet.getRow(r), 0, fmt));
      if (m.find()) {
        LocalDate from = LocalDate.parse(m.group(1), DMY);
        LocalDate to = LocalDate.parse(m.group(2), DMY);
        if (to.isBefore(from)) {
          throw notWiseEye("Period ends before it starts");
        }
        return new LocalDate[] {from, to};
      }
    }
    throw notWiseEye("Missing the line \"Từ ngày … đến ngày …\"");
  }

  private static WiseEyeLayout layoutOf(
      LocalDate[] period, Row header, Row sub, DataFormatter fmt) {
    List<Integer> dayCols = new ArrayList<>();
    List<Integer> dayNumbers = new ArrayList<>();
    Map<String, Integer> labelStart = new LinkedHashMap<>();
    for (int c = KIND_COL + 1; c < header.getLastCellNum(); c++) {
      Cell cell = header.getCell(c);
      if (cell != null && cell.getCellType() == CellType.NUMERIC) {
        dayCols.add(c);
        dayNumbers.add(dayNumberOf(cell, period));
      } else {
        String label = text(header, c, fmt).toLowerCase(Locale.ROOT);
        if (!label.isEmpty()) {
          labelStart.put(label, c);
        }
      }
    }
    if (dayCols.isEmpty()) {
      throw notWiseEye("No day columns next to \"Mã nhân viên\"");
    }
    checkDayColumns(period[0], period[1], dayNumbers);
    return new WiseEyeLayout(
        period[0],
        period[1],
        header.getRowNum(),
        List.copyOf(dayCols),
        totalColumns(labelStart, sub, fmt));
  }

  private static int dayNumberOf(Cell cell, LocalDate[] period) {
    double raw = cell.getNumericCellValue();
    if (!Double.isFinite(raw) || raw != Math.rint(raw) || raw < 1 || raw > 31) {
      throw notWiseEye("Cột ngày không khớp kỳ " + periodRange(period[0], period[1]));
    }
    return (int) raw;
  }

  private static void checkDayColumns(LocalDate from, LocalDate to, List<Integer> dayNumbers) {
    long expectedCount = ChronoUnit.DAYS.between(from, to) + 1;
    if (dayNumbers.size() != expectedCount) {
      throw notWiseEye("Cột ngày không khớp kỳ " + periodRange(from, to));
    }
    for (int i = 0; i < dayNumbers.size(); i++) {
      if (dayNumbers.get(i) != from.plusDays(i).getDayOfMonth()) {
        throw notWiseEye("Cột ngày không khớp kỳ " + periodRange(from, to));
      }
    }
  }

  private static String periodRange(LocalDate from, LocalDate to) {
    return from.format(DMY) + "–" + to.format(DMY);
  }

  private static Map<String, Integer> totalColumns(
      Map<String, Integer> labelStart, Row sub, DataFormatter fmt) {
    Map<String, Integer> cols = new LinkedHashMap<>();
    for (String[] total : TOTALS) {
      Integer start = startOf(labelStart, total[0]);
      if (start == null) {
        continue;
      }
      if (total[1].isEmpty()) {
        cols.put(total[2], start);
        continue;
      }
      for (int c = start; c < start + 3; c++) {
        if (total[1].equals(text(sub, c, fmt))) {
          cols.put(total[2], c);
          break;
        }
      }
    }
    return cols;
  }

  private static Integer startOf(Map<String, Integer> labelStart, String prefix) {
    return labelStart.entrySet().stream()
        .filter(e -> e.getKey().startsWith(prefix))
        .map(Map.Entry::getValue)
        .findFirst()
        .orElse(null);
  }

  private static BigDecimal plain(double value) {
    BigDecimal stripped = BigDecimal.valueOf(value).stripTrailingZeros();
    return stripped.scale() < 0 ? stripped.setScale(0) : stripped;
  }

  static String text(Row row, int col, DataFormatter fmt) {
    if (row == null) {
      return "";
    }
    Cell cell = row.getCell(col);
    return cell == null ? "" : fmt.formatCellValue(cell).strip();
  }

  static BusinessException notWiseEye(String detail) {
    return new BusinessException(
        AttendanceErrorCode.INVALID_IMPORT_FILE, "Not a Wise Eye On 39 statement: " + detail);
  }
}
