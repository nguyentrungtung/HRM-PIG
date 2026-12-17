package vn.hrmpig.shared.excel;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFCell;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.web.multipart.MultipartFile;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;

/**
 * Small all-or-nothing Excel imports (TASK-036 §3 G): read the first sheet of a template by column
 * title, build the template, and the error report (Dòng, Cột, Lý do).
 */
@SuppressWarnings("PMD.GodClass")
public final class ExcelImports {

  /** Largest accepted file. */
  public static final long MAX_BYTES = 10L * 1024 * 1024;

  /** Most data rows of one file. */
  public static final int MAX_ROWS = 5_000;

  private static final DateTimeFormatter VN_DATE =
      DateTimeFormatter.ofPattern("d/M/uuuu").withResolverStyle(ResolverStyle.STRICT);
  private static final Pattern PLAIN_INT = Pattern.compile("^\\d+(?:\\.0{1,2})?$");
  private static final Pattern COMMA_THOUSANDS =
      Pattern.compile("^\\d{1,3}(?:,\\d{3})+(?:\\.0{1,2})?$");
  private static final Pattern DOT_THOUSANDS =
      Pattern.compile("^\\d{1,3}(?:\\.\\d{3})+(?:,0{1,2})?$");

  private ExcelImports() {}

  /**
   * The data rows of {@code file}: the first non-blank row is the header and must hold every column
   * of {@code required}; blank rows are skipped. 422 {@code COMMON_IMPORT_FILE_INVALID} when the
   * file cannot be read.
   */
  public static List<ExcelRow> read(MultipartFile file, List<String> required) {
    checkSize(file);
    try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(checkedBytes(file)))) {
      return rows(wb.getSheetAt(0), required);
    } catch (IOException | RuntimeException e) {
      if (e instanceof BusinessException business) {
        throw business;
      }
      throw fileError("Không đọc được tệp: cần tệp Excel .xlsx theo mẫu");
    }
  }

  private static byte[] checkedBytes(MultipartFile file) throws IOException {
    byte[] bytes = file.getBytes();
    if (!WorkbookGuard.inflatesWithin(bytes, WorkbookGuard.MAX_INFLATED_BYTES)) {
      throw fileError("Tệp Excel giải nén quá lớn");
    }
    return bytes;
  }

  private static void checkSize(MultipartFile file) {
    if (file == null || file.isEmpty()) {
      throw fileError("Chọn một tệp .xlsx có dữ liệu");
    }
    if (file.getSize() > MAX_BYTES) {
      throw fileError("Tệp lớn hơn 10 MB");
    }
  }

  private static List<ExcelRow> rows(Sheet sheet, List<String> required) {
    DataFormatter formatter = new DataFormatter(Locale.US);
    Map<Integer, String> header = null;
    List<ExcelRow> rows = new ArrayList<>();
    for (Row row : sheet) {
      Map<Integer, String> cells = cells(row, formatter);
      if (cells.isEmpty()) {
        continue;
      }
      if (header == null) {
        header = cells;
        checkHeader(header, required);
        continue;
      }
      rows.add(new ExcelRow(row.getRowNum() + 1, byTitle(header, cells)));
      if (rows.size() > MAX_ROWS) {
        throw fileError("Tệp có hơn " + MAX_ROWS + " dòng dữ liệu");
      }
    }
    if (header == null || rows.isEmpty()) {
      throw fileError("Tệp không có dòng dữ liệu");
    }
    return rows;
  }

  private static Map<String, String> byTitle(
      Map<Integer, String> header, Map<Integer, String> cells) {
    Map<String, String> byTitle = new HashMap<>();
    header.forEach((column, title) -> {
      String value = cells.get(column);
      if (value != null) {
        byTitle.put(title, value);
      }
    });
    return byTitle;
  }

  private static Map<Integer, String> cells(Row row, DataFormatter formatter) {
    Map<Integer, String> cells = new LinkedHashMap<>();
    for (Cell cell : row) {
      String text = cellText(cell, formatter);
      if (text != null && !text.isBlank()) {
        cells.put(cell.getColumnIndex(), text.strip());
      }
    }
    return cells;
  }

  private static String cellText(Cell cell, DataFormatter formatter) {
    if (cell.getCellType() == CellType.FORMULA) {
      return formulaText(cell, formatter);
    }
    return cell.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)
        ? cell.getLocalDateTimeCellValue().toLocalDate().toString()
        : formatter.formatCellValue(cell);
  }

  private static String formulaText(Cell cell, DataFormatter formatter) {
    if (cell instanceof XSSFCell xssf && !xssf.getCTCell().isSetV()) {
      return null;
    }
    return switch (cell.getCachedFormulaResultType()) {
      case NUMERIC -> numericFormulaText(cell, formatter);
      case STRING -> cell.getStringCellValue();
      case BOOLEAN -> Boolean.toString(cell.getBooleanCellValue()).toUpperCase(Locale.ROOT);
      default -> null;
    };
  }

  private static String numericFormulaText(Cell cell, DataFormatter formatter) {
    if (DateUtil.isCellDateFormatted(cell)) {
      return cell.getLocalDateTimeCellValue().toLocalDate().toString();
    }
    CellStyle style = cell.getCellStyle();
    return style != null
        ? formatter.formatRawCellContents(
            cell.getNumericCellValue(), style.getDataFormat(), style.getDataFormatString())
        : BigDecimal.valueOf(cell.getNumericCellValue()).stripTrailingZeros().toPlainString();
  }

  private static void checkHeader(Map<Integer, String> header, List<String> required) {
    List<String> missing = required.stream().filter(title -> !header.containsValue(title)).toList();
    if (!missing.isEmpty()) {
      throw new BusinessException(
          CommonErrorCode.IMPORT_FILE_INVALID,
          "Thiếu cột: " + String.join(", ", missing),
          Map.of("missingColumns", missing));
    }
  }

  /** A date typed as a date cell (yyyy-MM-dd) or as text dd/MM/yyyy; null when it is neither. */
  public static LocalDate date(String text) {
    if (text == null) {
      return null;
    }
    try {
      return text.contains("/") ? LocalDate.parse(text, VN_DATE) : LocalDate.parse(text);
    } catch (DateTimeParseException e) {
      return null;
    }
  }

  /** A number with a dot or a comma as decimal mark; null when it is not one. */
  public static BigDecimal number(String text) {
    if (text == null) {
      return null;
    }
    try {
      return new BigDecimal(text.replace(',', '.'));
    } catch (NumberFormatException e) {
      return null;
    }
  }

  /**
   * A non-negative whole number in {@code [0, max]} (accepts plain digits, comma-grouped thousands
   * like {@code 10,000,000} / {@code 10,000,000.00}, or Vietnamese dot-grouped thousands like
   * {@code 730.000} / {@code 10.000.000}); null when invalid, fractional, negative, or out of
   * range.
   */
  public static Long wholeLong(String text, long max) {
    if (text == null) {
      return null;
    }
    String digits = wholeDigits(text.strip().replace(" ", "").replace("\u00A0", ""));
    if (digits == null) {
      return null;
    }
    try {
      long value = Long.parseLong(digits);
      return value <= max ? value : null;
    } catch (NumberFormatException ex) {
      return null;
    }
  }

  private static String wholeDigits(String cleaned) {
    if (PLAIN_INT.matcher(cleaned).matches()) {
      int dot = cleaned.indexOf('.');
      return dot >= 0 ? cleaned.substring(0, dot) : cleaned;
    }
    if (COMMA_THOUSANDS.matcher(cleaned).matches()) {
      int dot = cleaned.indexOf('.');
      String whole = dot >= 0 ? cleaned.substring(0, dot) : cleaned;
      return whole.replace(",", "");
    }
    if (DOT_THOUSANDS.matcher(cleaned).matches()) {
      int comma = cleaned.indexOf(',');
      String whole = comma >= 0 ? cleaned.substring(0, comma) : cleaned;
      return whole.replace(".", "");
    }
    return null;
  }

  /** 422 when any row was refused: nothing is written; the rows are in {@code errors}. */
  public static BusinessException rowsInvalid(int totalRows, List<RowError> errors) {
    List<Map<String, Object>> listed =
        errors.stream()
            .map(e ->
                Map.<String, Object>of(
                    "row", e.row(), "column", e.column(), "message", e.message()))
            .toList();
    return new BusinessException(
        CommonErrorCode.IMPORT_ROWS_INVALID,
        errors.size() + " dòng không hợp lệ, chưa ghi dòng nào",
        Map.of("totalRows", totalRows, "errors", listed));
  }

  private static BusinessException fileError(String detail) {
    return new BusinessException(CommonErrorCode.IMPORT_FILE_INVALID, detail);
  }
}
