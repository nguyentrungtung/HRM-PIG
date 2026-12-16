package vn.hrmpig.attendance.internal.service.punch;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import vn.hrmpig.attendance.internal.service.punch.TimekeeperFileParser.ParsedRow;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.excel.WorkbookGuard;

/**
 * Reads the Wise Eye On 39 "BẢNG THỐNG KÊ CHẤM CÔNG" export (TASK-036 AC7, AC8): a period line "Từ
 * ngày dd/MM/yyyy đến ngày dd/MM/yyyy", a header row with "Mã nhân viên" and day numbers, then per
 * employee a "Vào" row (first punch of each day + machine totals) and a "Ra" row (last punch). Unit
 * rows fill column A only. Cells "Off", "V" and blanks hold no punch.
 */
final class WiseEyeMatrixParser {

  private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("H:mm");
  private static final String IN = "Vào";
  private static final String OUT = "Ra";
  private static final int NAME_COL = 2;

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

  static WiseEyeSheet parse(InputStream input) {
    try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(checkedBytes(input)))) {
      Sheet sheet = wb.getSheetAt(0);
      DataFormatter fmt = new DataFormatter();
      return readBody(sheet, fmt, WiseEyeLayout.find(sheet, fmt));
    } catch (BusinessException ex) {
      throw ex;
    } catch (IOException | RuntimeException ex) {
      throw WiseEyeLayout.notWiseEye("Could not read the Wise Eye .xlsx file");
    }
  }

  /** The whole upload, refused when it would inflate beyond {@link WorkbookGuard}'s bound. */
  private static byte[] checkedBytes(InputStream input) throws IOException {
    byte[] bytes = input.readAllBytes();
    if (!WorkbookGuard.inflatesWithin(bytes, WorkbookGuard.MAX_INFLATED_BYTES)) {
      throw WiseEyeLayout.notWiseEye("The Wise Eye .xlsx file expands beyond the allowed size");
    }
    return bytes;
  }

  private static WiseEyeSheet readBody(Sheet sheet, DataFormatter fmt, WiseEyeLayout layout) {
    List<ParsedRow> punches = new ArrayList<>();
    List<MachineTotals> totals = new ArrayList<>();
    String unit = "";
    for (int r = layout.headerRow() + 2; r <= sheet.getLastRowNum(); r++) {
      Row row = sheet.getRow(r);
      String kind = text(row, WiseEyeLayout.KIND_COL, fmt);
      if (IN.equals(kind)) {
        String code = text(row, WiseEyeLayout.CODE_COL, fmt);
        readTimes(row, r, code, layout, fmt, punches);
        Row next = sheet.getRow(r + 1);
        if (OUT.equals(text(next, WiseEyeLayout.KIND_COL, fmt))) {
          readTimes(next, r + 1, code, layout, fmt, punches);
          r++;
        }
        totals.add(new MachineTotals(code, text(row, NAME_COL, fmt), unit, layout.totalsOf(row)));
      } else if (row != null
          && kind.isEmpty()
          && text(row, WiseEyeLayout.CODE_COL, fmt).isEmpty()) {
        String heading = text(row, 0, fmt);
        if (!heading.isEmpty() && !WiseEyeLayout.PERIOD.matcher(heading).find()) {
          unit = heading;
        }
      }
    }
    return new WiseEyeSheet(layout.from(), layout.to(), punches, totals);
  }

  private static void readTimes(
      Row row,
      int rowIndex,
      String code,
      WiseEyeLayout layout,
      DataFormatter fmt,
      List<ParsedRow> out) {
    for (int i = 0; i < layout.dayCols().size(); i++) {
      String raw = text(row, layout.dayCols().get(i), fmt);
      if (raw.isEmpty() || "Off".equalsIgnoreCase(raw) || "V".equalsIgnoreCase(raw)) {
        continue;
      }
      LocalDate day = layout.from().plusDays(i);
      String shown = day.format(WiseEyeLayout.DMY) + " " + raw;
      try {
        LocalTime time = LocalTime.parse(raw, HM);
        out.add(new ParsedRow(rowIndex + 1, code, shown, LocalDateTime.of(day, time), null));
      } catch (DateTimeParseException ex) {
        out.add(new ParsedRow(rowIndex + 1, code, shown, null, "Invalid time in Wise Eye cell"));
      }
    }
  }

  private static String text(Row row, int col, DataFormatter fmt) {
    return WiseEyeLayout.text(row, col, fmt);
  }
}
