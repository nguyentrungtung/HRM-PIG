package vn.hrmpig.employee.internal.service.importing;

import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;

/**
 * Formats date-styled numeric cells as ISO dates ({@code 1990-01-31}) whatever the cell's display
 * format, so {@link EmployeeRowMapper} reads them the same as typed dates; other cells as Excel
 * shows them.
 */
final class IsoDateFormatter extends DataFormatter {

  @Override
  public String formatRawCellContents(
      double value, int formatIndex, String formatString, boolean use1904Windowing) {
    if (DateUtil.isADateFormat(formatIndex, formatString) && DateUtil.isValidExcelDate(value)) {
      return DateUtil.getLocalDateTime(value, use1904Windowing).toLocalDate().toString();
    }
    return super.formatRawCellContents(value, formatIndex, formatString, use1904Windowing);
  }
}
