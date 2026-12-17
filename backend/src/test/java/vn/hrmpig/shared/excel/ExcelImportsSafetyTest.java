package vn.hrmpig.shared.excel;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FormulaEvaluator;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

/** Dates and zip sizes of import files are checked, never silently adjusted (TASK-036 review). */
class ExcelImportsSafetyTest {

  @Test
  void impossibleDatesAreRefusedNotRolledBack() {
    assertThat(ExcelImports.date("31/02/2026")).isNull();
    assertThat(ExcelImports.date("31/04/2026")).isNull();
    assertThat(ExcelImports.date("29/02/2028")).isEqualTo(LocalDate.of(2028, 2, 29));
    assertThat(ExcelImports.date("5/1/2026")).isEqualTo(LocalDate.of(2026, 1, 5));
  }

  @Test
  void workbookInflatingBeyondTheBoundIsRefused() throws IOException {
    byte[] bomb = zipOf(2 * 1024 * 1024);

    assertThat(WorkbookGuard.inflatesWithin(bomb, 1024 * 1024)).isFalse();
    assertThat(WorkbookGuard.inflatesWithin(bomb, 4 * 1024 * 1024)).isTrue();
    assertThat(WorkbookGuard.inflatesWithin("not a zip".getBytes(), 10)).isTrue();
  }

  @Test
  void readsCachedValuesOfFormulaCells() throws IOException {
    byte[] xlsx;
    try (XSSFWorkbook wb = new XSSFWorkbook();
        ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      Sheet sheet = wb.createSheet("Import");
      Row header = sheet.createRow(0);
      List<String> titles =
          List.of("Ngày", "Số", "Chuỗi", "Cờ", "Lỗi", "Chưa tính", "Thường ngày", "Thường số");
      for (int i = 0; i < titles.size(); i++) {
        header.createCell(i).setCellValue(titles.get(i));
      }

      CellStyle dateStyle = wb.createCellStyle();
      dateStyle.setDataFormat(wb.getCreationHelper().createDataFormat().getFormat("yyyy-mm-dd"));
      FormulaEvaluator eval = wb.getCreationHelper().createFormulaEvaluator();

      Row data = sheet.createRow(1);
      Cell dateFormula = data.createCell(0);
      dateFormula.setCellFormula("DATE(2026,1,15)");
      dateFormula.setCellStyle(dateStyle);
      eval.evaluateFormulaCell(dateFormula);

      Cell numFormula = data.createCell(1);
      numFormula.setCellFormula("10+2.5");
      eval.evaluateFormulaCell(numFormula);

      Cell strFormula = data.createCell(2);
      strFormula.setCellFormula("\"NV001\"");
      eval.evaluateFormulaCell(strFormula);

      Cell boolFormula = data.createCell(3);
      boolFormula.setCellFormula("TRUE()");
      eval.evaluateFormulaCell(boolFormula);

      Cell errFormula = data.createCell(4);
      errFormula.setCellFormula("1/0");
      eval.evaluateFormulaCell(errFormula);

      Cell unevaluatedFormula = data.createCell(5);
      unevaluatedFormula.setCellFormula("1+1");

      Cell plainDate = data.createCell(6);
      plainDate.setCellValue(LocalDate.of(2026, 2, 20));
      plainDate.setCellStyle(dateStyle);

      Cell plainNum = data.createCell(7);
      plainNum.setCellValue(7.5);

      wb.write(out);
      xlsx = out.toByteArray();
    }

    MockMultipartFile file =
        new MockMultipartFile(
            "file",
            "formulas.xlsx",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            xlsx);
    List<ExcelRow> rows = ExcelImports.read(file, List.of("Ngày", "Số"));

    assertThat(rows).hasSize(1);
    ExcelRow row = rows.get(0);
    assertThat(row.get("Ngày")).isEqualTo("2026-01-15");
    assertThat(ExcelImports.date(row.get("Ngày"))).isEqualTo(LocalDate.of(2026, 1, 15));
    assertThat(ExcelImports.number(row.get("Số"))).isEqualByComparingTo(new BigDecimal("12.5"));
    assertThat(row.get("Chuỗi")).isEqualTo("NV001");
    assertThat(row.get("Cờ")).isEqualTo("TRUE");
    assertThat(row.get("Lỗi")).isNull();
    assertThat(row.get("Chưa tính")).isNull();
    assertThat(ExcelImports.date(row.get("Thường ngày"))).isEqualTo(LocalDate.of(2026, 2, 20));
    assertThat(ExcelImports.number(row.get("Thường số")))
        .isEqualByComparingTo(new BigDecimal("7.5"));
  }

  @Test
  void wholeLongParsesPlainCommaAndDotGroupedIntegersAndRefusesInvalid() {
    long max = 999_999_999_999L;
    assertThat(ExcelImports.wholeLong("0", max)).isZero();
    assertThat(ExcelImports.wholeLong("730.000", max)).isEqualTo(730_000L);
    assertThat(ExcelImports.wholeLong("10.000.000", max)).isEqualTo(10_000_000L);
    assertThat(ExcelImports.wholeLong("10.000.000,00", max)).isEqualTo(10_000_000L);
    assertThat(ExcelImports.wholeLong("10,000,000", max)).isEqualTo(10_000_000L);
    assertThat(ExcelImports.wholeLong("10,000,000.00", max)).isEqualTo(10_000_000L);
    assertThat(ExcelImports.wholeLong("15500000.0", max)).isEqualTo(15_500_000L);
    assertThat(ExcelImports.wholeLong("1 000 000", max)).isEqualTo(1_000_000L);
    assertThat(ExcelImports.wholeLong("999999999999", max)).isEqualTo(max);

    assertThat(ExcelImports.wholeLong("10.5", max)).isNull();
    assertThat(ExcelImports.wholeLong("10,5", max)).isNull();
    assertThat(ExcelImports.wholeLong("-1", max)).isNull();
    assertThat(ExcelImports.wholeLong("-730.000", max)).isNull();
    assertThat(ExcelImports.wholeLong("10,00,000", max)).isNull();
    assertThat(ExcelImports.wholeLong("1000000000000", max)).isNull();
    assertThat(ExcelImports.wholeLong("99999999999999999999999", max)).isNull();
    assertThat(ExcelImports.wholeLong("abc", max)).isNull();
    assertThat(ExcelImports.wholeLong("", max)).isNull();
    assertThat(ExcelImports.wholeLong(null, max)).isNull();
  }

  private static byte[] zipOf(int zeros) throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    try (ZipOutputStream zip = new ZipOutputStream(out)) {
      zip.putNextEntry(new ZipEntry("xl/worksheets/sheet1.xml"));
      zip.write(new byte[zeros]);
      zip.closeEntry();
    }
    return out.toByteArray();
  }
}
