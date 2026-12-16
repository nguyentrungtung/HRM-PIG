package vn.hrmpig.shared.excel;

import jakarta.validation.constraints.Size;

/**
 * An invalid cell or row of an import file (BR-08 error report).
 *
 * @param row Excel row number (the header is row 1)
 * @param column column title, empty for the whole row
 * @param message why it is refused, in Vietnamese
 */
public record RowError(int row, @Size(max = 200) String column, @Size(max = 1000) String message) {}
