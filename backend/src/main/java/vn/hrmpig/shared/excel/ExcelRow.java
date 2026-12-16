package vn.hrmpig.shared.excel;

import java.util.Map;

/**
 * One data row of an import sheet.
 *
 * @param number Excel row number (the header is row 1)
 * @param cells non-blank cell texts by column title; date cells as yyyy-MM-dd
 */
public record ExcelRow(int number, Map<String, String> cells) {

  /** Copies the cells. */
  public ExcelRow {
    cells = Map.copyOf(cells);
  }

  /** The stripped text of {@code column}, or null when blank. */
  public String get(String column) {
    String value = cells.get(column);
    return value == null || value.isBlank() ? null : value.strip();
  }
}
