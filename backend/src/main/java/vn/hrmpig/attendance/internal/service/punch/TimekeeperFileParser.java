package vn.hrmpig.attendance.internal.service.punch;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.http.HttpStatus;
import vn.hrmpig.attendance.internal.entity.AttendanceImportMapping;
import vn.hrmpig.attendance.internal.service.AttendanceErrorCode;
import vn.hrmpig.attendance.internal.service.punch.TimekeeperRowParser.ColumnIndexes;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.ErrorCode;
import vn.hrmpig.shared.excel.WorkbookGuard;

/** Parses .xlsx and .csv timekeeper exports according to an {@link AttendanceImportMapping}. */
final class TimekeeperFileParser {

  /** Maximum number of data rows accepted in one timekeeper import file (SEC-14). */
  static final int MAX_ROWS = 50_000;

  /**
   * HTTP 422 status with stable {@code ATT_INVALID_IMPORT_FILE} code for hostile/malformed or
   * row-limit-exceeding import payloads (SEC-14, AC4), keeping Wise Eye 400 checks untouched.
   */
  static final ErrorCode UNPROCESSABLE_IMPORT_FILE =
      new ErrorCode() {
        @Override
        public String code() {
          return AttendanceErrorCode.INVALID_IMPORT_FILE.code();
        }

        @Override
        public HttpStatus status() {
          return HttpStatus.UNPROCESSABLE_CONTENT;
        }
      };

  private static final int MAX_FILE_BYTES = 20 * 1024 * 1024;

  private TimekeeperFileParser() {}

  record ParsedRow(
      int rowNumber,
      String attendanceCode,
      String rawTimestamp,
      LocalDateTime timestamp,
      String error) {}

  static List<ParsedRow> parse(
      String fileName, InputStream input, AttendanceImportMapping mapping) {
    String lower = fileName == null ? "" : fileName.toLowerCase(Locale.ROOT);
    if (lower.endsWith(".xlsx")) {
      return parseXlsx(input, mapping);
    }
    if (lower.endsWith(".csv")) {
      return TimekeeperCsvParser.parse(input, mapping);
    }
    throw new BusinessException(
        AttendanceErrorCode.INVALID_IMPORT_FILE, "Only .xlsx and .csv files are supported");
  }

  private static List<ParsedRow> parseXlsx(InputStream input, AttendanceImportMapping mapping) {
    try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(checkedBytes(input)))) {
      if (wb.getNumberOfSheets() == 0) {
        return List.of();
      }
      Sheet sheet = wb.getSheetAt(0);
      int headerIdx = mapping.getHeaderRow() - 1;
      Row headerRow = sheet.getRow(headerIdx);
      if (headerRow == null) {
        throw new BusinessException(
            AttendanceErrorCode.INVALID_IMPORT_MAPPING, "Header row not found in spreadsheet");
      }
      DataFormatter formatter = new DataFormatter();
      ColumnIndexes cols =
          TimekeeperRowParser.resolveColumns(readXlsxHeaders(headerRow, formatter), mapping);
      return readXlsxRows(sheet, headerIdx, cols, formatter, mapping);
    } catch (BusinessException ex) {
      throw ex;
    } catch (IOException | RuntimeException ex) {
      throw new BusinessException(UNPROCESSABLE_IMPORT_FILE, "Could not read .xlsx file");
    }
  }

  private static byte[] checkedBytes(InputStream input) throws IOException {
    byte[] bytes = input.readNBytes(MAX_FILE_BYTES + 1);
    if (bytes.length > MAX_FILE_BYTES) {
      throw new BusinessException(
          AttendanceErrorCode.INVALID_IMPORT_FILE, "File exceeds 20 MB limit");
    }
    if (!WorkbookGuard.inflatesWithin(bytes, WorkbookGuard.MAX_INFLATED_BYTES)) {
      throw new BusinessException(
          UNPROCESSABLE_IMPORT_FILE,
          "The .xlsx file expands beyond the allowed size or is corrupt");
    }
    return bytes;
  }

  private static List<ParsedRow> readXlsxRows(
      Sheet sheet,
      int headerIdx,
      ColumnIndexes cols,
      DataFormatter formatter,
      AttendanceImportMapping mapping) {
    List<ParsedRow> rows = new ArrayList<>();
    for (Row row : sheet) {
      if (row.getRowNum() <= headerIdx) {
        continue;
      }
      ParsedRow parsed = parseXlsxRow(row.getRowNum() + 1, row, cols, formatter, mapping);
      if (parsed != null) {
        if (rows.size() >= MAX_ROWS) {
          throw new BusinessException(
              UNPROCESSABLE_IMPORT_FILE, "File exceeds maximum " + MAX_ROWS + " data rows");
        }
        rows.add(parsed);
      }
    }
    return rows;
  }

  private static ParsedRow parseXlsxRow(
      int rowNum,
      Row row,
      ColumnIndexes cols,
      DataFormatter formatter,
      AttendanceImportMapping mapping) {
    if (row == null) {
      return null;
    }
    String code = cellText(row.getCell(cols.codeCol()), formatter);
    if ("SINGLE".equals(mapping.getTimeMode())) {
      return parseXlsxSingle(rowNum, code, row.getCell(cols.dtCol()), formatter, mapping);
    }
    String d = cellText(row.getCell(cols.dateCol()), formatter);
    String t = cellText(row.getCell(cols.timeCol()), formatter);
    if (code.isEmpty() && d.isEmpty() && t.isEmpty()) {
      return null;
    }
    return TimekeeperRowParser.parseSplit(rowNum, code, d, t, mapping);
  }

  private static ParsedRow parseXlsxSingle(
      int rowNum,
      String code,
      Cell cell,
      DataFormatter formatter,
      AttendanceImportMapping mapping) {
    if (isExcelDateCell(cell)) {
      LocalDateTime dt = cell.getLocalDateTimeCellValue();
      String raw = dt == null ? "" : dt.toString();
      if (code.isEmpty() && raw.isEmpty()) {
        return null;
      }
      if (code.isEmpty()) {
        return new ParsedRow(rowNum, code, raw, null, "Missing attendance code");
      }
      if (dt == null) {
        return new ParsedRow(rowNum, code, raw, null, "Invalid timestamp format");
      }
      return new ParsedRow(rowNum, code, raw, dt, null);
    }
    String raw = cellText(cell, formatter);
    if (code.isEmpty() && raw.isEmpty()) {
      return null;
    }
    return TimekeeperRowParser.parseSingle(rowNum, code, raw, mapping.getDatetimeFormat());
  }

  private static boolean isExcelDateCell(Cell cell) {
    return cell != null
        && cell.getCellType() == CellType.NUMERIC
        && DateUtil.isCellDateFormatted(cell);
  }

  private static Map<String, Integer> readXlsxHeaders(Row headerRow, DataFormatter formatter) {
    Map<String, Integer> map = new HashMap<>();
    for (int c = 0; c < headerRow.getLastCellNum(); c++) {
      String name = cellText(headerRow.getCell(c), formatter).toLowerCase(Locale.ROOT);
      if (!name.isEmpty()) {
        map.putIfAbsent(name, c);
      }
    }
    return map;
  }

  private static String cellText(Cell cell, DataFormatter formatter) {
    return cell == null ? "" : formatter.formatCellValue(cell).strip();
  }
}
