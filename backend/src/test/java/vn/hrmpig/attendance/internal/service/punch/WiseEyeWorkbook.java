package vn.hrmpig.attendance.internal.service.punch;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/**
 * Builds a "BẢNG THỐNG KÊ CHẤM CÔNG" sheet laid out like a real Wise Eye On 39 export (TASK-036):
 * title rows, a "Từ ngày … đến ngày …" line, two header rows, unit rows and two rows (Vào / Ra) per
 * employee, then the machine totals and the legend. Codes and names are made up.
 */
public final class WiseEyeWorkbook {

  private static final DateTimeFormatter DMY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
  private static final String[] DOW = {"T2", "T3", "T4", "T5", "T6", "T7", "CN"};

  private final YearMonth month;
  private final List<Object[]> body = new ArrayList<>();

  /** An empty statement for {@code month}. */
  public WiseEyeWorkbook(YearMonth month) {
    this.month = month;
  }

  /** A unit heading row (only column A is filled). */
  public WiseEyeWorkbook unit(String name) {
    body.add(new Object[] {"   " + name});
    return this;
  }

  /**
   * One employee: {@code in[d]} / {@code out[d]} are the cells of day d+1 ("HH:mm", "Off", "V", ""
   * or null); {@code totals} are the 15 machine totals NT, CT, giờ NT, giờ CT, trễ lần, trễ phút,
   * sớm lần, sớm phút, TC1..TC3, vắng KP, OM, TS, R.
   */
  public WiseEyeWorkbook employee(
      int stt, String code, String name, String[] in, String[] out, double... totals) {
    int days = month.lengthOfMonth();
    Object[] vao = new Object[4 + days + totals.length];
    vao[0] = stt;
    vao[1] = code;
    vao[2] = name;
    vao[3] = "Vào";
    final Object[] ra = new Object[4 + days];
    ra[3] = "Ra";
    for (int d = 0; d < days; d++) {
      vao[4 + d] = d < in.length ? in[d] : null;
      ra[4 + d] = d < out.length ? out[d] : null;
    }
    for (int i = 0; i < totals.length; i++) {
      vao[4 + days + i] = totals[i];
    }
    body.add(vao);
    body.add(ra);
    return this;
  }

  /** The .xlsx bytes. */
  public byte[] bytes() {
    try (XSSFWorkbook wb = new XSSFWorkbook();
        ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      Sheet sheet = wb.createSheet("ThongKe");
      int r = 0;
      write(sheet, r++, "Đơn vị: Công ty mẫu");
      write(sheet, r++, "Địa chỉ: Số 1 Đường Mẫu");
      write(sheet, r++, "BẢNG THỐNG KÊ CHẤM CÔNG");
      LocalDate from = month.atDay(1);
      LocalDate to = month.atEndOfMonth();
      write(sheet, r++, "Từ ngày " + from.format(DMY) + " đến ngày " + to.format(DMY));
      r++;
      write(sheet, r++, header1());
      write(sheet, r++, header2());
      for (Object[] cells : body) {
        write(sheet, r++, cells);
      }
      r++;
      write(sheet, r++, "Ghi chú:");
      write(sheet, r, "V: Vắng (không có chấm công); Tr: Đi trễ; Sm: Về sớm");
      wb.write(out);
      return out.toByteArray();
    } catch (IOException ex) {
      throw new UncheckedIOException(ex);
    }
  }

  private Object[] header1() {
    int days = month.lengthOfMonth();
    List<Object> cells = new ArrayList<>(List.of("STT", "Mã nhân viên", "Tên nhân viên", ""));
    for (int d = 1; d <= days; d++) {
      cells.add(d);
    }
    cells.addAll(
        java.util.Arrays.asList(
            "Ngày công",
            null,
            "Giờ công",
            null,
            "Vào trễ",
            null,
            "Ra sớm",
            null,
            "Tăng ca (giờ)",
            null,
            null,
            "Vắng KP",
            "Ngày nghỉ",
            null,
            null));
    return cells.toArray();
  }

  private Object[] header2() {
    int days = month.lengthOfMonth();
    List<Object> cells = new ArrayList<>(java.util.Arrays.asList(null, null, null, null));
    for (int d = 1; d <= days; d++) {
      cells.add(DOW[month.atDay(d).getDayOfWeek().getValue() - 1]);
    }
    cells.addAll(
        java.util.Arrays.asList(
            "NT", "CT", "NT", "CT", "Lần", "Phút", "Lần", "Phút", "TC1", "TC2", "TC3", null, "OM",
            "TS", "R"));
    return cells.toArray();
  }

  private static void write(Sheet sheet, int rowIndex, Object... cells) {
    Row row = sheet.createRow(rowIndex);
    for (int c = 0; c < cells.length; c++) {
      Object value = cells[c];
      if (value instanceof Number n) {
        row.createCell(c).setCellValue(n.doubleValue());
      } else if (value != null) {
        row.createCell(c).setCellValue(value.toString());
      }
    }
  }
}
