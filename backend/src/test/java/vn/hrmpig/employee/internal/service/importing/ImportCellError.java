package vn.hrmpig.employee.internal.service.importing;

/**
 * An invalid cell of an import file (BR-08 error report).
 *
 * @param row Excel row number (the header is row 1)
 * @param column template column title, empty for the whole row
 * @param message why it is refused, in Vietnamese
 */
public record ImportCellError(int row, String column, String message) {}
