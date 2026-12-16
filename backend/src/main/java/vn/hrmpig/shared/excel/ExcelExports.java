package vn.hrmpig.shared.excel;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Objects;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/** Safe Excel export helpers with formula-injection neutralization (SEC-14, TASK-025). */
public final class ExcelExports {

  private static final int MIN_COLUMN_CHARS = 14;
  private static final int MAX_COLUMN_CHARS = 48;

  private ExcelExports() {}

  /**
   * Neutralizes Excel formula injection (SEC-14) by prefixing strings starting with {@code =},
   * {@code +}, {@code -}, {@code @}, {@code \t}, or {@code \r} with a single quote.
   */
  public static String safeCellValue(String value) {
    if (value == null || value.isEmpty()) {
      return "";
    }
    char first = value.charAt(0);
    if (first == '='
        || first == '+'
        || first == '-'
        || first == '@'
        || first == '\t'
        || first == '\r') {
      return "'" + value;
    }
    return value;
  }

  /** Builds a multi-sheet {@code .xlsx} workbook with bold headers and safe string values. */
  public static byte[] workbook(List<SheetSpec> sheets) {
    Objects.requireNonNull(sheets, "sheets");
    try (XSSFWorkbook wb = new XSSFWorkbook()) {
      CellStyle headerStyle = boldStyle(wb);
      for (SheetSpec spec : sheets) {
        writeSheet(wb, spec, headerStyle);
      }
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      wb.write(out);
      return out.toByteArray();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static void writeSheet(XSSFWorkbook wb, SheetSpec spec, CellStyle headerStyle) {
    Sheet sheet = wb.createSheet(spec.name());
    int colCount = spec.headers().size();
    int[] maxWidths = new int[colCount];

    Row header = sheet.createRow(0);
    for (int c = 0; c < colCount; c++) {
      String text = safeCellValue(spec.headers().get(c));
      Cell cell = header.createCell(c);
      cell.setCellValue(text);
      cell.setCellStyle(headerStyle);
      maxWidths[c] = Math.max(MIN_COLUMN_CHARS, text.length() + 4);
    }
    sheet.createFreezePane(0, 1);

    List<List<Object>> rows = spec.rows();
    for (int r = 0; r < rows.size(); r++) {
      Row row = sheet.createRow(r + 1);
      List<Object> values = rows.get(r);
      for (int c = 0; c < colCount && c < values.size(); c++) {
        Object val = values.get(c);
        Cell cell = row.createCell(c);
        if (val instanceof Number num) {
          cell.setCellValue(num.doubleValue());
          maxWidths[c] = Math.max(maxWidths[c], num.toString().length() + 3);
        } else if (val != null) {
          String safe = safeCellValue(val.toString());
          cell.setCellValue(safe);
          maxWidths[c] = Math.max(maxWidths[c], safe.length() + 3);
        } else {
          cell.setCellValue("");
        }
      }
    }

    for (int c = 0; c < colCount; c++) {
      sheet.setColumnWidth(c, Math.min(maxWidths[c], MAX_COLUMN_CHARS) * 256);
    }
  }

  private static CellStyle boldStyle(XSSFWorkbook wb) {
    Font font = wb.createFont();
    font.setBold(true);
    CellStyle style = wb.createCellStyle();
    style.setFont(font);
    return style;
  }

  /** One sheet in an exported workbook. */
  public record SheetSpec(String name, List<String> headers, List<List<Object>> rows) {
    /** Validates and copies headers and rows defensively. */
    public SheetSpec {
      Objects.requireNonNull(name, "name");
      headers = List.copyOf(headers);
      rows = List.copyOf(rows);
    }
  }
}
