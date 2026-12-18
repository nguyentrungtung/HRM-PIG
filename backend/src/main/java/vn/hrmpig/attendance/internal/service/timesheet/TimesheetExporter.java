package vn.hrmpig.attendance.internal.service.timesheet;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.attendance.internal.dto.AttendanceSymbolDto;
import vn.hrmpig.attendance.internal.dto.TimesheetDayDto;
import vn.hrmpig.attendance.internal.dto.TimesheetResponse;
import vn.hrmpig.attendance.internal.dto.TimesheetRowResponse;
import vn.hrmpig.attendance.internal.dto.TimesheetTotalsDto;
import vn.hrmpig.attendance.internal.service.AttendanceGuard;
import vn.hrmpig.audit.AuditAction;
import vn.hrmpig.audit.AuditEntry;
import vn.hrmpig.audit.AuditFacade;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.shared.excel.ExcelExports;

/**
 * The timesheet as an .xlsx file (AC22): one symbol cell per day, the month totals, and the symbol
 * legend under the table. Only the employees inside the caller's data scope are written.
 */
@Service
public class TimesheetExporter {

  /** What each code stands for, in the legend. */
  static final Map<String, String> LABELS =
      Map.ofEntries(
          Map.entry(TimesheetRule.WORK, "Đi làm"),
          Map.entry(TimesheetRule.ABSENT, "Vắng không phép"),
          Map.entry(TimesheetRule.MISSING_OUT, "Thiếu giờ ra"),
          Map.entry(TimesheetRule.MISSING_IN, "Thiếu giờ vào"),
          Map.entry(TimesheetRule.HOLIDAY, "Nghỉ lễ"),
          Map.entry(TimesheetRule.WEEKLY_OFF, "Nghỉ tuần"),
          Map.entry(TimesheetRule.OUTSIDE, "Ngoài thời gian làm việc"),
          Map.entry(AbsenceKind.ANNUAL.name(), "Nghỉ phép năm"),
          Map.entry(AbsenceKind.UNPAID.name(), "Nghỉ không lương"),
          Map.entry(AbsenceKind.BUSINESS_TRIP.name(), "Công tác"),
          Map.entry(AbsenceKind.SICK.name(), "Nghỉ ốm"),
          Map.entry(AbsenceKind.CHILD_SICK.name(), "Nghỉ con ốm"),
          Map.entry(AbsenceKind.MATERNITY.name(), "Nghỉ thai sản"),
          Map.entry(AbsenceKind.PRENATAL.name(), "Nghỉ khám thai"),
          Map.entry(AbsenceKind.RECOVERY.name(), "Nghỉ dưỡng sức"),
          Map.entry(AbsenceKind.MARRIAGE.name(), "Nghỉ kết hôn"),
          Map.entry(AbsenceKind.CHILD_MARRIAGE.name(), "Nghỉ con kết hôn"),
          Map.entry(AbsenceKind.FUNERAL.name(), "Nghỉ tang"),
          Map.entry(AbsenceKind.PERSONAL_PAID.name(), "Nghỉ riêng có lương"));

  private static final String ENTITY = "TIMESHEET";
  private static final int FIXED_COLUMNS = 4;
  private static final int HEADER_ROW = 2;
  private static final int NARROW = 5 * 256;
  private static final String[] WEEKDAYS = {"T2", "T3", "T4", "T5", "T6", "T7", "CN"};

  private final TimesheetService service;
  private final AttendanceGuard guard;
  private final AuditFacade audit;

  TimesheetExporter(TimesheetService service, AttendanceGuard guard, AuditFacade audit) {
    this.service = service;
    this.guard = guard;
    this.audit = audit;
  }

  /** The workbook of {@code month}; the export is written to the audit log (TASK-036 §3 E2). */
  @Transactional
  public byte[] export(UUID companyId, YearMonth month) {
    TimesheetResponse sheet = service.get(companyId, month);
    CallerAccess caller = guard.caller();
    audit.record(
        new AuditEntry(
            companyId,
            new AuditEntry.Actor(caller.accountId(), caller.email()),
            AuditAction.VIEW_SENSITIVE,
            ENTITY,
            service.find(companyId, month).getId(),
            List.of("export")));
    return workbook(sheet, month);
  }

  /** The file name of the export of {@code month}. */
  public static String fileName(YearMonth month) {
    return "bang-cong-" + month + ".xlsx";
  }

  static byte[] workbook(TimesheetResponse sheet, YearMonth month) {
    try (XSSFWorkbook wb = new XSSFWorkbook()) {
      Styles styles = new Styles(wb);
      Sheet s = wb.createSheet("Bảng công " + month);
      title(s, styles, sheet, month);
      List<String> totals = totalHeaders(sheet.lateBuckets());
      header(s, styles, month, totals);
      int r = HEADER_ROW + 2;
      int n = 1;
      for (TimesheetRowResponse row : sheet.rows()) {
        line(s.createRow(r++), styles, n++, row, month);
      }
      legend(s, styles, r + 1, sheet.legend());
      s.createFreezePane(FIXED_COLUMNS, HEADER_ROW + 2);
      s.setColumnWidth(0, NARROW);
      s.setColumnWidth(1, 12 * 256);
      s.setColumnWidth(2, 26 * 256);
      s.setColumnWidth(3, 20 * 256);
      for (int d = 0; d < month.lengthOfMonth(); d++) {
        s.setColumnWidth(FIXED_COLUMNS + d, NARROW);
      }
      for (int t = 0; t < totals.size(); t++) {
        s.setColumnWidth(FIXED_COLUMNS + month.lengthOfMonth() + t, 11 * 256);
      }
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      wb.write(out);
      return out.toByteArray();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static void title(Sheet s, Styles styles, TimesheetResponse sheet, YearMonth month) {
    Row row = s.createRow(0);
    String status = "CLOSED".equals(sheet.status()) ? "Đã chốt" : "Tạm tính";
    row.createCell(0)
        .setCellValue(
            "BẢNG CÔNG THÁNG %02d/%d (%s)"
                .formatted(month.getMonthValue(), month.getYear(), status));
    row.getCell(0).setCellStyle(styles.bold);
  }

  private static void header(Sheet s, Styles styles, YearMonth month, List<String> totals) {
    Row top = s.createRow(HEADER_ROW);
    Row weekdays = s.createRow(HEADER_ROW + 1);
    String[] fixed = {"STT", "Mã NV", "Họ và tên", "Đơn vị"};
    for (int c = 0; c < fixed.length; c++) {
      cell(top, c, fixed[c], styles.header);
      cell(weekdays, c, "", styles.header);
    }
    for (int d = 1; d <= month.lengthOfMonth(); d++) {
      LocalDate date = month.atDay(d);
      int c = FIXED_COLUMNS + d - 1;
      cell(top, c, String.valueOf(d), styles.header);
      cell(weekdays, c, WEEKDAYS[date.getDayOfWeek().getValue() - 1], styles.header);
    }
    int c = FIXED_COLUMNS + month.lengthOfMonth();
    for (String label : totals) {
      cell(top, c, label, styles.header);
      cell(weekdays, c++, "", styles.header);
    }
  }

  /** Labels of the total columns, in the order {@link #totals} writes them. */
  static List<String> totalHeaders(List<Integer> buckets) {
    List<String> labels =
        new ArrayList<>(
            List.of(
                "Công chuẩn",
                "Công làm",
                "Nghỉ lễ",
                "Phép năm",
                "Công tác",
                "Tổng công hưởng lương",
                "Nghỉ không lương",
                "Nghỉ hưởng BHXH",
                "Vắng không phép",
                "Thiếu dữ liệu"));
    for (int i = 0; i <= buckets.size(); i++) {
      labels.add(lateLabel(buckets, i));
    }
    labels.addAll(
        List.of(
            "Phút muộn",
            "Lần về sớm",
            "Phút về sớm",
            "Phút về muộn",
            "Giờ làm thêm",
            "Giờ làm thêm quy đổi",
            "Không đóng BHXH"));
    return labels;
  }

  private static String lateLabel(List<Integer> buckets, int i) {
    if (buckets.isEmpty()) {
      return "Lần muộn";
    }
    if (i == 0) {
      return "Muộn < " + buckets.get(0) + "p";
    }
    if (i == buckets.size()) {
      return "Muộn ≥ " + buckets.get(i - 1) + "p";
    }
    return "Muộn " + buckets.get(i - 1) + "–" + buckets.get(i) + "p";
  }

  private static void line(
      Row row, Styles styles, int number, TimesheetRowResponse employee, YearMonth month) {
    cell(row, 0, String.valueOf(number), styles.cell);
    cell(row, 1, employee.employeeCode(), styles.cell);
    cell(row, 2, employee.fullName(), styles.cell);
    cell(row, 3, employee.unitName() == null ? "" : employee.unitName(), styles.cell);
    for (TimesheetDayDto day : employee.days()) {
      int c = FIXED_COLUMNS + day.date().getDayOfMonth() - 1;
      boolean off = day.standardUnits().signum() == 0;
      cell(row, c, day.symbol(), off ? styles.off : styles.day);
    }
    int c = FIXED_COLUMNS + month.lengthOfMonth();
    for (Object value : totals(employee.totals())) {
      if (value instanceof Number amount) {
        row.createCell(c).setCellValue(amount.doubleValue());
        row.getCell(c).setCellStyle(styles.cell);
      } else {
        cell(row, c, String.valueOf(value), styles.cell);
      }
      c++;
    }
  }

  /** The total values of one employee, in the order of {@link #totalHeaders}. */
  static List<Object> totals(TimesheetTotalsDto t) {
    Map<String, BigDecimal> absence = t.absenceUnits();
    List<Object> values =
        new ArrayList<>(
            List.of(
                t.standardUnits(),
                t.workUnits(),
                t.holidayUnits(),
                absence.getOrDefault(AbsenceKind.ANNUAL.name(), BigDecimal.ZERO),
                absence.getOrDefault(AbsenceKind.BUSINESS_TRIP.name(), BigDecimal.ZERO),
                t.paidUnits(),
                t.unpaidUnits(),
                t.insuranceUnits(),
                t.absentUnits(),
                t.missingDays()));
    values.addAll(t.lateCounts());
    values.addAll(
        List.of(
            t.lateMinutes(),
            t.earlyCount(),
            t.earlyMinutes(),
            t.lateStayMinutes(),
            t.overtimeHours(),
            t.overtimeWeightedHours(),
            t.noSocialInsurance() ? "x" : ""));
    return values;
  }

  private static void legend(Sheet s, Styles styles, int from, List<AttendanceSymbolDto> legend) {
    Row head = s.createRow(from);
    cell(head, 1, "Ký hiệu", styles.bold);
    cell(head, 2, "Ý nghĩa", styles.bold);
    int r = from + 1;
    for (AttendanceSymbolDto item : legend) {
      Row row = s.createRow(r++);
      cell(row, 1, item.symbol(), styles.cell);
      cell(row, 2, LABELS.getOrDefault(item.code(), item.code()), styles.cell);
    }
    Row note = s.createRow(r + 1);
    cell(
        note,
        1,
        "Ô ghép hai buổi: Sáng/Chiều, vd. P/X = sáng nghỉ phép, chiều đi làm; X/2 = nửa công.",
        null);
  }

  private static void cell(Row row, int column, String value, CellStyle style) {
    row.createCell(column).setCellValue(ExcelExports.safeCellValue(value));
    if (style != null) {
      row.getCell(column).setCellStyle(style);
    }
  }

  /** Cell styles shared by the workbook. */
  private static final class Styles {
    final CellStyle bold;
    final CellStyle header;
    final CellStyle cell;
    final CellStyle day;
    final CellStyle off;

    Styles(XSSFWorkbook wb) {
      Font font = wb.createFont();
      font.setBold(true);
      bold = wb.createCellStyle();
      bold.setFont(font);
      header = bordered(wb);
      header.setFont(font);
      header.setAlignment(HorizontalAlignment.CENTER);
      header.setWrapText(true);
      header.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
      header.setFillPattern(FillPatternType.SOLID_FOREGROUND);
      cell = bordered(wb);
      day = bordered(wb);
      day.setAlignment(HorizontalAlignment.CENTER);
      off = bordered(wb);
      off.setAlignment(HorizontalAlignment.CENTER);
      off.setFillForegroundColor(IndexedColors.LIGHT_YELLOW.getIndex());
      off.setFillPattern(FillPatternType.SOLID_FOREGROUND);
    }

    private static CellStyle bordered(XSSFWorkbook wb) {
      CellStyle style = wb.createCellStyle();
      style.setBorderTop(BorderStyle.THIN);
      style.setBorderBottom(BorderStyle.THIN);
      style.setBorderLeft(BorderStyle.THIN);
      style.setBorderRight(BorderStyle.THIN);
      return style;
    }
  }
}
