package vn.hrmpig.shared.excel;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;

/** Formula injection protection (SEC-14) and multi-sheet export helpers (TASK-025). */
class ExcelExportsTest {

  @Test
  void escapesFormulaInjectionPrefixes() {
    assertThat(ExcelExports.safeCellValue("=SUM(A1:A5)")).isEqualTo("'=SUM(A1:A5)");
    assertThat(ExcelExports.safeCellValue("+cmd|' /C calc'!A0")).isEqualTo("'+cmd|' /C calc'!A0");
    assertThat(ExcelExports.safeCellValue("-2+3")).isEqualTo("'-2+3");
    assertThat(ExcelExports.safeCellValue("@SUM(1,1)")).isEqualTo("'@SUM(1,1)");
    assertThat(ExcelExports.safeCellValue("\t=1+1")).isEqualTo("'\t=1+1");
    assertThat(ExcelExports.safeCellValue("\r=1+1")).isEqualTo("'\r=1+1");

    assertThat(ExcelExports.safeCellValue("Nguyễn Văn A")).isEqualTo("Nguyễn Văn A");
    assertThat(ExcelExports.safeCellValue("")).isEmpty();
    assertThat(ExcelExports.safeCellValue(null)).isEmpty();
  }

  @Test
  void writesMultiSheetWorkbookWithEscapedStringsAndNumericCells() throws IOException {
    byte[] bytes =
        ExcelExports.workbook(
            List.of(
                new ExcelExports.SheetSpec(
                    "Tổng hợp theo công ty",
                    List.of("Công ty", "Cuối kỳ", "Tỉ lệ (%)"),
                    List.of(
                        List.of("=HYPERLINK(\"http://evil\")", 12, new BigDecimal("8.33")),
                        List.of("Công ty A", 0, 0.0))),
                new ExcelExports.SheetSpec(
                    "Chi tiết theo đơn vị",
                    List.of("Đơn vị", "Ghi chú"),
                    List.of(List.of("+Phòng IT", "@note")))));

    try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
      assertThat(wb.getNumberOfSheets()).isEqualTo(2);

      Sheet summary = wb.getSheetAt(0);
      assertThat(summary.getSheetName()).isEqualTo("Tổng hợp theo công ty");
      assertThat(summary.getRow(0).getCell(0).getStringCellValue()).isEqualTo("Công ty");
      assertThat(summary.getRow(1).getCell(0).getStringCellValue())
          .isEqualTo("'=HYPERLINK(\"http://evil\")");
      assertThat(summary.getRow(1).getCell(1).getCellType()).isEqualTo(CellType.NUMERIC);
      assertThat(summary.getRow(1).getCell(1).getNumericCellValue()).isEqualTo(12.0);
      assertThat(summary.getRow(1).getCell(2).getNumericCellValue()).isEqualTo(8.33);

      Sheet units = wb.getSheetAt(1);
      assertThat(units.getSheetName()).isEqualTo("Chi tiết theo đơn vị");
      assertThat(units.getRow(1).getCell(0).getStringCellValue()).isEqualTo("'+Phòng IT");
      assertThat(units.getRow(1).getCell(1).getStringCellValue()).isEqualTo("'@note");
    }

    ResponseEntity<byte[]> response = ExcelSheets.download("bao-cao.xlsx", bytes);
    assertThat(response.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION))
        .contains("bao-cao.xlsx");
  }
}
