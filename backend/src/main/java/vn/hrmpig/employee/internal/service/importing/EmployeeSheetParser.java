package vn.hrmpig.employee.internal.service.importing;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import vn.hrmpig.employee.internal.service.EmployeeErrorCode;
import vn.hrmpig.shared.BusinessException;

/**
 * Reads the first sheet of an import file (US-06): checks the header row against the template (AC3)
 * and returns the non-blank data rows. Cell checks are {@link EmployeeRowMapper}'s.
 */
public final class EmployeeSheetParser {

  /** Most data rows one file may hold (US-06 data notes). */
  public static final int MAX_ROWS = 5000;

  private static final DataFormatter FORMATTER = new DataFormatter();

  private EmployeeSheetParser() {}

  /**
   * Parses an .xlsx stream.
   *
   * @param in the file
   * @return data rows in file order
   * @throws BusinessException EMPLOYEE_IMPORT_COLUMNS with {@code missingColumns}, or
   *     EMPLOYEE_IMPORT_FILE for an unreadable, empty or oversized file
   */
  public static List<ImportRow> parse(InputStream in) {
    try (Workbook workbook = open(in)) {
      if (workbook.getNumberOfSheets() == 0) {
        throw fileError("The file has no sheet");
      }
      Sheet sheet = workbook.getSheetAt(0);
      Row header = sheet.getRow(sheet.getFirstRowNum());
      if (header == null) {
        throw fileError("The file has no header row");
      }
      return dataRows(sheet, header.getRowNum(), positions(header));
    } catch (IOException e) {
      throw fileError("Could not read the file");
    }
  }

  private static List<ImportRow> dataRows(
      Sheet sheet, int headerRow, Map<ImportColumn, Integer> positions) {
    if (sheet.getLastRowNum() - headerRow > MAX_ROWS * 2) {
      throw tooMany();
    }
    List<ImportRow> rows = new ArrayList<>();
    for (int r = headerRow + 1; r <= sheet.getLastRowNum(); r++) {
      Map<ImportColumn, String> cells = cells(sheet.getRow(r), positions);
      if (!cells.isEmpty()) {
        rows.add(new ImportRow(r + 1, cells));
      }
      if (rows.size() > MAX_ROWS) {
        throw tooMany();
      }
    }
    if (rows.isEmpty()) {
      throw fileError("The file has no data rows");
    }
    return rows;
  }

  private static Workbook open(InputStream in) {
    try {
      return new XSSFWorkbook(in);
    } catch (IOException | RuntimeException e) {
      // POI reports a non-OOXML or broken zip as various runtime exceptions
      throw fileError("The file is not an .xlsx workbook");
    }
  }

  private static Map<ImportColumn, Integer> positions(Row header) {
    Map<ImportColumn, Integer> positions = new EnumMap<>(ImportColumn.class);
    for (Cell cell : header) {
      ImportColumn.ofHeader(FORMATTER.formatCellValue(cell))
          .ifPresent(c -> positions.putIfAbsent(c, cell.getColumnIndex()));
    }
    List<String> missing = new ArrayList<>();
    for (ImportColumn column : ImportColumn.values()) {
      if (column.required() && !positions.containsKey(column)) {
        missing.add(column.title());
      }
    }
    if (!missing.isEmpty()) {
      throw new BusinessException(
          EmployeeErrorCode.IMPORT_COLUMNS,
          "The header row lacks template columns: " + String.join(", ", missing),
          Map.of("missingColumns", List.copyOf(missing)));
    }
    return positions;
  }

  private static Map<ImportColumn, String> cells(Row row, Map<ImportColumn, Integer> positions) {
    Map<ImportColumn, String> cells = new EnumMap<>(ImportColumn.class);
    if (row == null) {
      return cells;
    }
    positions.forEach((column, index) -> {
      String text = text(row.getCell(index));
      if (!text.isBlank()) {
        cells.put(column, text.strip());
      }
    });
    return cells;
  }

  private static String text(Cell cell) {
    if (cell == null) {
      return "";
    }
    if (cell.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
      return cell.getLocalDateTimeCellValue().toLocalDate().toString();
    }
    return FORMATTER.formatCellValue(cell);
  }

  private static BusinessException tooMany() {
    return fileError("The file has more than " + MAX_ROWS + " data rows");
  }

  private static BusinessException fileError(String detail) {
    return new BusinessException(EmployeeErrorCode.IMPORT_FILE, detail);
  }
}
