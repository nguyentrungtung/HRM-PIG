package vn.hrmpig.employee.internal.service.importing;

import java.util.EnumMap;
import java.util.Map;

/**
 * One data row of the import file.
 *
 * @param rowNumber Excel row number (the header is row 1)
 * @param cells non-blank cell texts by column, dates as yyyy-MM-dd when typed as dates
 */
public record ImportRow(int rowNumber, Map<ImportColumn, String> cells) {

  /** Copies the cells. */
  public ImportRow {
    cells = cells.isEmpty() ? Map.of() : Map.copyOf(new EnumMap<>(cells));
  }

  /** The stripped text of {@code column}, or null when blank. */
  public String get(ImportColumn column) {
    String value = cells.get(column);
    return value == null || value.isBlank() ? null : value.strip();
  }
}
