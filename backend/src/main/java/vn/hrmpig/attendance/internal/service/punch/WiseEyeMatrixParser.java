package vn.hrmpig.attendance.internal.service.punch;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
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
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import vn.hrmpig.attendance.internal.service.AttendanceErrorCode;
import vn.hrmpig.attendance.internal.service.punch.TimekeeperFileParser.ParsedRow;
import vn.hrmpig.shared.BusinessException;

/**
 * Reads the Wise Eye On 39 "BẢNG THỐNG KÊ CHẤM CÔNG" export (TASK-036 AC7, AC8): a period line "Từ
 * ngày dd/MM/yyyy đến ngày dd/MM/yyyy", a header row with "Mã nhân viên" and day numbers, then per
 * employee a "Vào" row (first punch of each day + machine totals) and a "Ra" row (last punch). Unit
 * rows fill column A only. Cells "Off", "V" and blanks hold no punch.
 */
final class WiseEyeMatrixParser {

  private static final Pattern PERIOD =
      Pattern.compile("Từ ngày\\s+(\\d{2}/\\d{2}/\\d{4})\\s+đến ngày\\s+(\\d{2}/\\d{2}/\\d{4})");
  private static final DateTimeFormatter DMY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
  private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("H:mm");
  private static final String CODE_HEADER = "mã nhân viên";
  private static final String IN = "Vào";
  private static final String OUT = "Ra";
  private static final int CODE_COL = 1;
  private static final int NAME_COL = 2;
  private static final int KIND_COL = 3;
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

  private WiseEyeMatrixParser() {}

  /**
   * One parsed statement.
   *
   * @param from first day of the period
   * @param to last day of the period
   * @param punches one row per time cell, in file order (rowNumber = 1-based Excel row)
   * @param totals the machine totals of each employee, for comparison only
   */
  record WiseEyeSheet(
      LocalDate from, LocalDate to, List<ParsedRow> punches, List<MachineTotals> totals) {}

  /**
   * Totals the machine computed for one employee.
   *
   * @param attendanceCode code in the machine
   * @param employeeName name in the machine
   * @param unit the unit heading above the employee, or empty
   * @param values totals by key (workDaysNormal, lateCount, lateMinutes …)
   */
  record MachineTotals(
      String attendanceCode, String employeeName, String unit, Map<String, BigDecimal> values) {}

  private record Layout(int headerRow, List<Integer> dayCols, Map<String, Integer> totalCols) {}

  static WiseEyeSheet parse(InputStream input) {
    try (Workbook wb = new XSSFWorkbook(input)) {
      Sheet sheet = wb.getSheetAt(0);
      DataFormatter fmt = new DataFormatter();
      LocalDate[] period = findPeriod(sheet, fmt);
      Layout layout = findLayout(sheet, fmt);
      return readBody(sheet, fmt, layout, period);
    } catch (BusinessException ex) {
      throw ex;
    } catch (IOException | RuntimeException ex) {
      throw notWiseEye("Could not read the Wise Eye .xlsx file");
    }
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

  private static Layout findLayout(Sheet sheet, DataFormatter fmt) {
    for (int r = 0; r <= Math.min(sheet.getLastRowNum(), MAX_HEADER_SCAN); r++) {
      Row row = sheet.getRow(r);
      if (row != null && CODE_HEADER.equalsIgnoreCase(text(row, CODE_COL, fmt))) {
        return layoutOf(row, sheet.getRow(r + 1), fmt);
      }
    }
    throw notWiseEye("Missing the header row \"Mã nhân viên\"");
  }

  private static Layout layoutOf(Row header, Row sub, DataFormatter fmt) {
    List<Integer> dayCols = new ArrayList<>();
    Map<String, Integer> labelStart = new LinkedHashMap<>();
    for (int c = KIND_COL + 1; c < header.getLastCellNum(); c++) {
      Cell cell = header.getCell(c);
      if (cell != null && cell.getCellType() == CellType.NUMERIC) {
        dayCols.add(c);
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
    return new Layout(header.getRowNum(), dayCols, totalColumns(labelStart, sub, fmt));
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

  private static WiseEyeSheet readBody(
      Sheet sheet, DataFormatter fmt, Layout layout, LocalDate[] period) {
    List<ParsedRow> punches = new ArrayList<>();
    List<MachineTotals> totals = new ArrayList<>();
    String unit = "";
    for (int r = layout.headerRow() + 2; r <= sheet.getLastRowNum(); r++) {
      Row row = sheet.getRow(r);
      String kind = text(row, KIND_COL, fmt);
      if (IN.equals(kind)) {
        String code = text(row, CODE_COL, fmt);
        readTimes(row, r, code, layout, period[0], fmt, punches);
        Row next = sheet.getRow(r + 1);
        if (OUT.equals(text(next, KIND_COL, fmt))) {
          readTimes(next, r + 1, code, layout, period[0], fmt, punches);
          r++;
        }
        totals.add(
            new MachineTotals(code, text(row, NAME_COL, fmt), unit, readTotals(row, layout)));
      } else if (row != null && kind.isEmpty() && text(row, CODE_COL, fmt).isEmpty()) {
        String heading = text(row, 0, fmt);
        if (!heading.isEmpty() && !PERIOD.matcher(heading).find()) {
          unit = heading;
        }
      }
    }
    return new WiseEyeSheet(period[0], period[1], punches, totals);
  }

  @SuppressWarnings("PMD.ExcessiveParameterList")
  private static void readTimes(
      Row row,
      int rowIndex,
      String code,
      Layout layout,
      LocalDate from,
      DataFormatter fmt,
      List<ParsedRow> out) {
    for (int i = 0; i < layout.dayCols().size(); i++) {
      String raw = text(row, layout.dayCols().get(i), fmt);
      if (raw.isEmpty() || "Off".equalsIgnoreCase(raw) || "V".equalsIgnoreCase(raw)) {
        continue;
      }
      LocalDate day = from.plusDays(i);
      String shown = day.format(DMY) + " " + raw;
      try {
        LocalTime time = LocalTime.parse(raw, HM);
        out.add(new ParsedRow(rowIndex + 1, code, shown, LocalDateTime.of(day, time), null));
      } catch (DateTimeParseException ex) {
        out.add(new ParsedRow(rowIndex + 1, code, shown, null, "Invalid time in Wise Eye cell"));
      }
    }
  }

  private static Map<String, BigDecimal> readTotals(Row row, Layout layout) {
    Map<String, BigDecimal> values = new LinkedHashMap<>();
    layout
        .totalCols()
        .forEach((key, col) -> {
          Cell cell = row.getCell(col);
          if (cell != null && cell.getCellType() == CellType.NUMERIC) {
            values.put(key, plain(cell.getNumericCellValue()));
          }
        });
    return values;
  }

  private static BigDecimal plain(double value) {
    BigDecimal stripped = BigDecimal.valueOf(value).stripTrailingZeros();
    return stripped.scale() < 0 ? stripped.setScale(0) : stripped;
  }

  private static String text(Row row, int col, DataFormatter fmt) {
    if (row == null) {
      return "";
    }
    Cell cell = row.getCell(col);
    return cell == null ? "" : fmt.formatCellValue(cell).strip();
  }

  private static BusinessException notWiseEye(String detail) {
    return new BusinessException(
        AttendanceErrorCode.INVALID_IMPORT_FILE, "Not a Wise Eye On 39 statement: " + detail);
  }
}
