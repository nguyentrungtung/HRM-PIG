package vn.hrmpig.shared.excel;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/** Workbooks of the small Excel imports (TASK-036 §3 G): the template and the error report. */
public final class ExcelSheets {

  private static final int TEXT_FORMAT = 49; // built-in "@": keeps leading zeros of codes

  private ExcelSheets() {}

  /**
   * The template: sheet {@code name} with the header row, then sheet "Hướng dẫn" with one line per
   * column (title, required, how to fill it).
   */
  public static byte[] template(String name, List<String[]> columns) {
    try (XSSFWorkbook wb = new XSSFWorkbook()) {
      CellStyle bold = bold(wb);
      CellStyle text = wb.createCellStyle();
      text.setDataFormat((short) TEXT_FORMAT);
      Sheet data = wb.createSheet(name);
      Row header = data.createRow(0);
      for (int c = 0; c < columns.size(); c++) {
        header.createCell(c).setCellValue(columns.get(c)[0]);
        header.getCell(c).setCellStyle(bold);
        data.setDefaultColumnStyle(c, text);
        data.setColumnWidth(c, 22 * 256);
      }
      data.createFreezePane(0, 1);
      Sheet guide = wb.createSheet("Hướng dẫn");
      line(guide.createRow(0), bold, "Cột", "Bắt buộc", "Cách nhập");
      for (int c = 0; c < columns.size(); c++) {
        line(guide.createRow(c + 1), null, columns.get(c));
      }
      guide.setColumnWidth(0, 24 * 256);
      guide.setColumnWidth(2, 80 * 256);
      return bytes(wb);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /** The error report: one row per refused cell (Dòng, Cột, Lý do). */
  public static byte[] errorReport(List<RowError> errors) {
    try (XSSFWorkbook wb = new XSSFWorkbook()) {
      Sheet sheet = wb.createSheet("Lỗi");
      line(sheet.createRow(0), bold(wb), "Dòng", "Cột", "Lý do");
      for (int i = 0; i < errors.size(); i++) {
        RowError e = errors.get(i);
        Row row = sheet.createRow(i + 1);
        row.createCell(0).setCellValue(e.row());
        row.createCell(1).setCellValue(ExcelExports.safeCellValue(e.column()));
        row.createCell(2).setCellValue(ExcelExports.safeCellValue(e.message()));
      }
      sheet.setColumnWidth(1, 24 * 256);
      sheet.setColumnWidth(2, 70 * 256);
      return bytes(wb);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /** {@code body} as a downloaded .xlsx named {@code name}. */
  public static ResponseEntity<byte[]> download(String name, byte[] body) {
    return ResponseEntity.ok()
        .contentType(
            MediaType.parseMediaType(
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
        .header(
            HttpHeaders.CONTENT_DISPOSITION,
            ContentDisposition.attachment()
                .filename(name, StandardCharsets.UTF_8)
                .build()
                .toString())
        .body(body);
  }

  private static CellStyle bold(XSSFWorkbook wb) {
    Font font = wb.createFont();
    font.setBold(true);
    CellStyle style = wb.createCellStyle();
    style.setFont(font);
    return style;
  }

  private static void line(Row row, CellStyle style, String... values) {
    for (int c = 0; c < values.length; c++) {
      row.createCell(c).setCellValue(values[c]);
      if (style != null) {
        row.getCell(c).setCellStyle(style);
      }
    }
  }

  private static byte[] bytes(XSSFWorkbook wb) throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    wb.write(out);
    return out.toByteArray();
  }
}
