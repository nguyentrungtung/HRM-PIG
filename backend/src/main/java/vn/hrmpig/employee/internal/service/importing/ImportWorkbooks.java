package vn.hrmpig.employee.internal.service.importing;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import vn.hrmpig.shared.excel.ExcelExports;

/** Builds the import template and the error report as .xlsx (US-06). */
public final class ImportWorkbooks {

  private static final int TEXT_FORMAT = 49; // built-in "@": keeps leading zeros of ids and phones

  private ImportWorkbooks() {}

  /** The template: sheet "Hồ sơ" with the header row, sheet "Hướng dẫn" describing each column. */
  public static byte[] template() {
    try (XSSFWorkbook wb = new XSSFWorkbook()) {
      CellStyle bold = bold(wb);
      CellStyle text = wb.createCellStyle();
      text.setDataFormat((short) TEXT_FORMAT);
      Sheet data = wb.createSheet("Hồ sơ");
      Row header = data.createRow(0);
      ImportColumn[] columns = ImportColumn.values();
      for (int c = 0; c < columns.length; c++) {
        header.createCell(c).setCellValue(columns[c].header());
        header.getCell(c).setCellStyle(bold);
        data.setDefaultColumnStyle(c, text);
        data.setColumnWidth(c, 22 * 256);
      }
      data.createFreezePane(0, 1);
      Sheet guide = wb.createSheet("Hướng dẫn");
      row(guide, 0, bold, "Cột", "Bắt buộc", "Cách nhập");
      for (int c = 0; c < columns.length; c++) {
        row(
            guide,
            c + 1,
            null,
            columns[c].title(),
            columns[c].required() ? "Có" : "",
            columns[c].hint());
      }
      row(
          guide,
          columns.length + 2,
          null,
          "Lưu ý",
          "",
          "Tối đa "
              + EmployeeSheetParser.MAX_ROWS
              + " dòng. Có dòng lỗi thì không dòng nào được"
              + " nhập; sửa theo báo cáo lỗi rồi tải lại. Mã nhân viên do hệ thống tự sinh.");
      guide.setColumnWidth(0, 26 * 256);
      guide.setColumnWidth(2, 80 * 256);
      return bytes(wb);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /** Error report: one row per invalid cell (Dòng, Cột, Lý do). */
  public static byte[] errorReport(List<ImportCellError> errors) {
    try (XSSFWorkbook wb = new XSSFWorkbook()) {
      Sheet sheet = wb.createSheet("Lỗi");
      row(sheet, 0, bold(wb), "Dòng", "Cột", "Lý do");
      for (int i = 0; i < errors.size(); i++) {
        ImportCellError e = errors.get(i);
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

  private static CellStyle bold(XSSFWorkbook wb) {
    Font font = wb.createFont();
    font.setBold(true);
    CellStyle style = wb.createCellStyle();
    style.setFont(font);
    return style;
  }

  private static void row(Sheet sheet, int index, CellStyle style, String... values) {
    Row row = sheet.createRow(index);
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
