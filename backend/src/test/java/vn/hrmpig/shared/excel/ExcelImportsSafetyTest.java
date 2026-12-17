package vn.hrmpig.shared.excel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FormulaEvaluator;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import vn.hrmpig.shared.BusinessException;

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

  @Test
  void rejectsXxeWorkbookSafely(@TempDir Path tempDir) throws IOException {
    String sentinel = "XXE_SENTINEL_EXCEL_IMPORTS_045";
    Path externalFile = tempDir.resolve("external.txt");
    Files.writeString(externalFile, sentinel, StandardCharsets.UTF_8);

    byte[] base;
    try (XSSFWorkbook wb = new XSSFWorkbook();
        ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      Sheet sheet = wb.createSheet("Import");
      Row header = sheet.createRow(0);
      header.createCell(0).setCellValue("Mã NV");
      Row data = sheet.createRow(1);
      data.createCell(0).setCellValue("NV001");
      wb.write(out);
      base = out.toByteArray();
    }

    byte[] xxe = injectXxe(base, externalFile.toUri().toString());
    MockMultipartFile file =
        new MockMultipartFile(
            "file",
            "xxe.xlsx",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            xxe);

    assertThatThrownBy(() -> ExcelImports.read(file, List.of("Mã NV")))
        .isInstanceOfSatisfying(
            BusinessException.class,
            ex -> {
              assertThat(ex.getErrorCode().code()).isEqualTo("COMMON_IMPORT_FILE_INVALID");
              assertThat(ex.getMessage()).doesNotContain(sentinel);
            });
  }

  @Test
  void errorReportEscapesFormulaInjection() throws IOException {
    byte[] report =
        ExcelSheets.errorReport(
            List.of(
                new RowError(2, "=SUM(A1:A5)", "+cmd|' /C calc'!A0"),
                new RowError(3, "-col", "@note"),
                new RowError(4, "\t=1", "\r+2"),
                new RowError(5, null, "Hợp lệ bình thường")));

    try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(report))) {
      Sheet sheet = wb.getSheetAt(0);
      assertThat(sheet.getRow(1).getCell(1).getStringCellValue()).isEqualTo("'=SUM(A1:A5)");
      assertThat(sheet.getRow(1).getCell(2).getStringCellValue()).isEqualTo("'+cmd|' /C calc'!A0");
      assertThat(sheet.getRow(2).getCell(1).getStringCellValue()).isEqualTo("'-col");
      assertThat(sheet.getRow(2).getCell(2).getStringCellValue()).isEqualTo("'@note");
      assertThat(sheet.getRow(3).getCell(1).getStringCellValue()).isEqualTo("'\t=1");
      assertThat(sheet.getRow(3).getCell(2).getStringCellValue()).isEqualTo("'\r+2");
      assertThat(sheet.getRow(4).getCell(1).getStringCellValue()).isEmpty();
      assertThat(sheet.getRow(4).getCell(2).getStringCellValue()).isEqualTo("Hợp lệ bình thường");
    }
  }

  private static byte[] injectXxe(byte[] xlsx, String externalUri) throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(xlsx));
        ZipOutputStream zip = new ZipOutputStream(out)) {
      ZipEntry entry;
      while ((entry = in.getNextEntry()) != null) {
        byte[] content = in.readAllBytes();
        if ("xl/worksheets/sheet1.xml".equals(entry.getName())) {
          String xml = new String(content, StandardCharsets.UTF_8);
          String doctype = "<!DOCTYPE worksheet [<!ENTITY xxe SYSTEM \"" + externalUri + "\">]>";
          int declEnd = xml.indexOf("?>");
          xml =
              declEnd >= 0
                  ? xml.substring(0, declEnd + 2) + doctype + xml.substring(declEnd + 2)
                  : doctype + xml;
          xml =
              xml.replace(
                  "<sheetData>",
                  "<sheetData><row r=\"99\"><c r=\"A99\""
                      + " t=\"inlineStr\"><is><t>&xxe;</t></is></c></row>");
          content = xml.getBytes(StandardCharsets.UTF_8);
        }
        zip.putNextEntry(new ZipEntry(entry.getName()));
        zip.write(content);
        zip.closeEntry();
      }
    }
    return out.toByteArray();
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
