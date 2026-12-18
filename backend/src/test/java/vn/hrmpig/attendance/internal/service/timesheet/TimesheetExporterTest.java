package vn.hrmpig.attendance.internal.service.timesheet;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import vn.hrmpig.attendance.internal.dto.AttendanceSymbolDto;
import vn.hrmpig.attendance.internal.dto.TimesheetDayDto;
import vn.hrmpig.attendance.internal.dto.TimesheetResponse;
import vn.hrmpig.attendance.internal.dto.TimesheetRowResponse;
import vn.hrmpig.attendance.internal.dto.TimesheetTotalsDto;

/** SEC-14 (TASK-045 TC-09): formula-injection neutralization in timesheet exports. */
class TimesheetExporterTest {

  @Test
  void escapesFormulaInjectionCells() throws IOException {
    YearMonth month = YearMonth.of(2026, 12);
    TimesheetTotalsDto totals =
        new TimesheetTotalsDto(
            BigDecimal.valueOf(22),
            BigDecimal.valueOf(21),
            BigDecimal.valueOf(22),
            BigDecimal.ZERO,
            Map.of(),
            0,
            List.of(0),
            0,
            0,
            0,
            0,
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            BigDecimal.ZERO,
            false);

    TimesheetRowResponse hostileRow =
        new TimesheetRowResponse(
            UUID.randomUUID(),
            "=SUM(A1:A5)",
            "+cmd|' /C calc'!A0",
            UUID.randomUUID(),
            "-1+1",
            List.of(
                new TimesheetDayDto(
                    LocalDate.of(2026, 12, 1),
                    "@note",
                    BigDecimal.ONE,
                    BigDecimal.ONE,
                    0,
                    0,
                    0,
                    BigDecimal.ZERO,
                    false,
                    List.of(),
                    null,
                    false,
                    BigDecimal.ZERO)),
            totals);

    TimesheetRowResponse normalRow =
        new TimesheetRowResponse(
            UUID.randomUUID(),
            "NV001",
            "Nguyễn Văn An",
            UUID.randomUUID(),
            "Phòng Nhân sự",
            List.of(
                new TimesheetDayDto(
                    LocalDate.of(2026, 12, 1),
                    "X",
                    BigDecimal.ONE,
                    BigDecimal.ONE,
                    0,
                    0,
                    0,
                    BigDecimal.ZERO,
                    false,
                    List.of(),
                    null,
                    false,
                    BigDecimal.ZERO)),
            totals);

    TimesheetResponse response =
        new TimesheetResponse(
            UUID.randomUUID(),
            "2026-12",
            "DRAFT",
            Instant.now(),
            "HR",
            null,
            null,
            0,
            List.of(),
            List.of(
                new AttendanceSymbolDto("\r+2", "\t=1", "X"),
                new AttendanceSymbolDto(TimesheetRule.WORK, "X", "X")),
            List.of(hostileRow, normalRow));

    byte[] bytes = TimesheetExporter.workbook(response, month);

    try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
      Sheet sheet = wb.getSheetAt(0);
      Row firstEmployee = sheet.getRow(4);
      assertThat(firstEmployee.getCell(1).getStringCellValue()).isEqualTo("'=SUM(A1:A5)");
      assertThat(firstEmployee.getCell(2).getStringCellValue()).isEqualTo("'+cmd|' /C calc'!A0");
      assertThat(firstEmployee.getCell(3).getStringCellValue()).isEqualTo("'-1+1");
      assertThat(firstEmployee.getCell(4).getStringCellValue()).isEqualTo("'@note");

      // Numeric totals remain numeric cells, unaffected by string escaping
      Cell standardUnitsCell = firstEmployee.getCell(4 + month.lengthOfMonth());
      assertThat(standardUnitsCell.getCellType()).isEqualTo(CellType.NUMERIC);
      assertThat(standardUnitsCell.getNumericCellValue()).isEqualTo(22.0);

      // Normal text values are left untouched
      Row secondEmployee = sheet.getRow(5);
      assertThat(secondEmployee.getCell(1).getStringCellValue()).isEqualTo("NV001");
      assertThat(secondEmployee.getCell(2).getStringCellValue()).isEqualTo("Nguyễn Văn An");
      assertThat(secondEmployee.getCell(3).getStringCellValue()).isEqualTo("Phòng Nhân sự");
      assertThat(secondEmployee.getCell(4).getStringCellValue()).isEqualTo("X");

      // Legend escapes \t and \r formula prefixes
      Row firstLegend = sheet.getRow(8);
      assertThat(firstLegend.getCell(1).getStringCellValue()).isEqualTo("'\t=1");
      assertThat(firstLegend.getCell(2).getStringCellValue()).isEqualTo("'\r+2");
    }
  }
}
