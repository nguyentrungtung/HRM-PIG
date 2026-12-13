package vn.hrmpig.employee.internal.service.importing;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.poi.ss.util.CellReference;
import org.apache.poi.xssf.eventusermodel.XSSFSheetXMLHandler.SheetContentsHandler;
import org.apache.poi.xssf.usermodel.XSSFComment;
import vn.hrmpig.employee.internal.service.EmployeeErrorCode;
import vn.hrmpig.shared.BusinessException;

/**
 * Collects the rows of a streamed sheet: the first non-blank row is the header, matched against the
 * template; later non-blank rows become {@link ImportRow}s. Blank rows that only carry formatting
 * are skipped but counted, so a sheet of a million empty rows is still refused.
 */
final class SheetRowCollector implements SheetContentsHandler {

  /** Rows of any kind read before giving up. */
  static final int MAX_PHYSICAL_ROWS = 100_000;

  private final List<ImportRow> rows = new ArrayList<>();
  private final Map<Integer, String> current = new HashMap<>();
  private Map<ImportColumn, Integer> positions;
  private int physicalRows;
  private int nextColumn;

  @Override
  public void startRow(int rowNum) {
    physicalRows++;
    if (physicalRows > MAX_PHYSICAL_ROWS) {
      throw tooMany();
    }
    current.clear();
    nextColumn = 0;
  }

  @Override
  public void endRow(int rowNum) {
    if (current.isEmpty()) {
      return;
    }
    if (positions == null) {
      positions = headerPositions(current);
      return;
    }
    Map<ImportColumn, String> cells = new EnumMap<>(ImportColumn.class);
    positions.forEach((column, index) -> {
      String text = current.get(index);
      if (text != null) {
        cells.put(column, text);
      }
    });
    if (!cells.isEmpty()) {
      rows.add(new ImportRow(rowNum + 1, cells));
      if (rows.size() > EmployeeSheetParser.MAX_ROWS) {
        throw tooMany();
      }
    }
  }

  @Override
  public void cell(String cellReference, String formattedValue, XSSFComment comment) {
    int column = cellReference == null ? nextColumn : new CellReference(cellReference).getCol();
    nextColumn = column + 1;
    if (formattedValue != null && !formattedValue.isBlank()) {
      current.put(column, formattedValue.strip());
    }
  }

  /** The data rows read; fails when the sheet had no header or no data. */
  List<ImportRow> rows() {
    if (positions == null) {
      throw EmployeeSheetParser.fileError("The file has no header row");
    }
    if (rows.isEmpty()) {
      throw EmployeeSheetParser.fileError("The file has no data rows");
    }
    return rows;
  }

  private static Map<ImportColumn, Integer> headerPositions(Map<Integer, String> header) {
    Map<ImportColumn, Integer> found = new EnumMap<>(ImportColumn.class);
    header.entrySet().stream()
        .sorted(Map.Entry.comparingByKey())
        .forEach(e ->
            ImportColumn.ofHeader(e.getValue()).ifPresent(c -> found.putIfAbsent(c, e.getKey())));
    List<String> missing = new ArrayList<>();
    for (ImportColumn column : ImportColumn.values()) {
      if (column.required() && !found.containsKey(column)) {
        missing.add(column.title());
      }
    }
    if (!missing.isEmpty()) {
      throw new BusinessException(
          EmployeeErrorCode.IMPORT_COLUMNS,
          "The header row lacks template columns: " + String.join(", ", missing),
          Map.of("missingColumns", List.copyOf(missing)));
    }
    return found;
  }

  private static BusinessException tooMany() {
    return EmployeeSheetParser.fileError(
        "The file has more than " + EmployeeSheetParser.MAX_ROWS + " data rows");
  }
}
