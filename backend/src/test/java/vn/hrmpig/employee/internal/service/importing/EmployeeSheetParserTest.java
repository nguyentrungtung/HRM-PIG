package vn.hrmpig.employee.internal.service.importing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import vn.hrmpig.employee.Gender;
import vn.hrmpig.employee.internal.dto.EmployeeRequest;
import vn.hrmpig.shared.BusinessException;

/** US-06 (TASK-021 TC-07, TC-08): reading the template and turning cells into requests. */
class EmployeeSheetParserTest {

  private static final UUID COMPANY = UUID.randomUUID();
  private static final UUID UNIT = UUID.randomUUID();
  private static final UUID MANAGER = UUID.randomUUID();

  @Test
  void readsTheTemplateAndSkipsBlankRows() {
    byte[] file =
        workbook(
            ImportColumn.titles(),
            row("Nguyễn Văn An", "01/05/1990", "Nam", "001090000001", "0912345678"),
            new String[0],
            row("Trần Thị Bình", "1991-02-03", "Nữ", "001090000002", "0912345679"));

    List<ImportRow> rows = EmployeeSheetParser.parse(new ByteArrayInputStream(file));

    assertThat(rows).extracting(ImportRow::rowNumber).containsExactly(2, 4);
    assertThat(rows.get(0).get(ImportColumn.FULL_NAME)).isEqualTo("Nguyễn Văn An");
    assertThat(rows.get(0).get(ImportColumn.NATIONAL_ID)).isEqualTo("001090000001");
    assertThat(rows.get(1).get(ImportColumn.ADDRESS)).isNull();
  }

  @Test
  void readsRealDateCells() {
    try (XSSFWorkbook wb = new XSSFWorkbook()) {
      Sheet sheet = wb.createSheet("Hồ sơ");
      header(sheet, ImportColumn.titles());
      Row row = sheet.createRow(1);
      String[] values = row("A", "", "Nam", "001090000001", "0912345678");
      for (int i = 0; i < values.length; i++) {
        row.createCell(i).setCellValue(values[i]);
      }
      CellStyle date = wb.createCellStyle();
      date.setDataFormat(wb.getCreationHelper().createDataFormat().getFormat("dd/mm/yyyy"));
      row.getCell(ImportColumn.DATE_OF_BIRTH.ordinal()).setCellValue(LocalDate.of(1990, 5, 1));
      row.getCell(ImportColumn.DATE_OF_BIRTH.ordinal()).setCellStyle(date);

      List<ImportRow> rows = EmployeeSheetParser.parse(new ByteArrayInputStream(bytes(wb)));

      assertThat(rows.get(0).get(ImportColumn.DATE_OF_BIRTH)).isEqualTo("1990-05-01");
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  @Test
  void readsFormulaResultsAndIgnoresFormattedBlankRows() {
    try (XSSFWorkbook wb = new XSSFWorkbook()) {
      Sheet sheet = wb.createSheet("Hồ sơ");
      header(sheet, ImportColumn.titles());
      Row row = sheet.createRow(1);
      String[] values = row("A", "01/05/1990", "Nam", "", "0912345678");
      for (int i = 0; i < values.length; i++) {
        row.createCell(i).setCellValue(values[i]);
      }
      row.getCell(ImportColumn.NATIONAL_ID.ordinal()).setCellFormula("\"00109000000\"&\"1\"");
      wb.getCreationHelper().createFormulaEvaluator().evaluateAll();
      CellStyle bold = wb.createCellStyle();
      bold.setFillPattern(org.apache.poi.ss.usermodel.FillPatternType.SOLID_FOREGROUND);
      for (int r = 2; r < 20_000; r++) {
        sheet.createRow(r).createCell(0).setCellStyle(bold);
      }

      List<ImportRow> rows = EmployeeSheetParser.parse(new ByteArrayInputStream(bytes(wb)));

      assertThat(rows).hasSize(1);
      assertThat(rows.get(0).get(ImportColumn.NATIONAL_ID)).isEqualTo("001090000001");
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  @Test
  void rejectsZipBombBeforeReadingIt() throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    try (ZipOutputStream zip = new ZipOutputStream(out)) {
      zip.putNextEntry(new ZipEntry("xl/worksheets/sheet1.xml"));
      byte[] zeros = new byte[1024 * 1024];
      for (int i = 0; i < 70; i++) {
        zip.write(zeros);
      }
      zip.closeEntry();
    }

    assertThatThrownBy(() -> EmployeeSheetParser.parse(new ByteArrayInputStream(out.toByteArray())))
        .isInstanceOfSatisfying(
            BusinessException.class,
            e -> {
              assertThat(e.getErrorCode().code()).isEqualTo("EMPLOYEE_IMPORT_FILE");
              assertThat(e.getMessage()).contains("expands");
            });
  }

  @Test
  void rejectsWrongColumns() {
    String[] titles =
        Arrays.stream(ImportColumn.titles())
            .filter(t -> !t.startsWith("CCCD"))
            .toArray(String[]::new);

    assertThatThrownBy(() -> EmployeeSheetParser.parse(new ByteArrayInputStream(workbook(titles))))
        .isInstanceOfSatisfying(
            BusinessException.class,
            e -> {
              assertThat(e.getErrorCode().code()).isEqualTo("EMPLOYEE_IMPORT_COLUMNS");
              assertThat(e.getProperties()).containsEntry("missingColumns", List.of("CCCD"));
            });
  }

  @Test
  void rejectsEmptyOversizedOrNonXlsx() {
    assertCode(workbook(ImportColumn.titles()), "EMPLOYEE_IMPORT_FILE");
    assertCode("ho ten,cccd".getBytes(StandardCharsets.UTF_8), "EMPLOYEE_IMPORT_FILE");
    String[][] many = new String[EmployeeSheetParser.MAX_ROWS + 2][];
    many[0] = ImportColumn.titles();
    for (int i = 1; i < many.length; i++) {
      many[i] = row("A" + i, "01/05/1990", "Nam", "001090000001", "0912345678");
    }
    assertCode(workbook(many), "EMPLOYEE_IMPORT_FILE");
  }

  @Test
  void reportsEveryCellError() {
    ImportRow bad =
        new ImportRow(
            7,
            Map.of(
                ImportColumn.FULL_NAME, "An",
                ImportColumn.DATE_OF_BIRTH, "31/02/1990",
                ImportColumn.GENDER, "Không rõ",
                ImportColumn.PHONE, "12345",
                ImportColumn.EMAIL, "khong-phai-email",
                ImportColumn.HIRE_DATE, "02/01/2024",
                ImportColumn.UNIT_CODE, "KHONG-CO",
                ImportColumn.JOB_TITLE, "NV",
                ImportColumn.MANAGER_CODE, "X999"));
    EmployeeRowMapper mapper =
        new EmployeeRowMapper(COMPANY, Map.of("dev", UNIT), Map.of("pig00001", MANAGER));

    EmployeeRowMapper.Result result = mapper.map(bad);

    assertThat(result.request()).isNull();
    assertThat(result.errors())
        .extracting(ImportCellError::column)
        .containsExactlyInAnyOrder(
            "Ngày sinh",
            "Giới tính",
            "CCCD",
            "Số điện thoại",
            "Email",
            "Mã đơn vị",
            "Mã NV quản lý");
    assertThat(result.errors()).allMatch(e -> e.row() == 7);
  }

  @Test
  void mapsValidRow() {
    ImportRow good =
        new ImportRow(
            2,
            Map.of(
                ImportColumn.FULL_NAME, " Nguyễn Văn An ",
                ImportColumn.DATE_OF_BIRTH, "01/05/1990",
                ImportColumn.GENDER, "nam",
                ImportColumn.NATIONAL_ID, "001090000001",
                ImportColumn.PHONE, "0912345678",
                ImportColumn.EMAIL, "an@example.com",
                ImportColumn.HIRE_DATE, "2024-01-02",
                ImportColumn.UNIT_CODE, "DEV",
                ImportColumn.JOB_TITLE, "Lập trình viên",
                ImportColumn.MANAGER_CODE, "PIG00001"));
    EmployeeRowMapper mapper =
        new EmployeeRowMapper(COMPANY, Map.of("dev", UNIT), Map.of("pig00001", MANAGER));

    EmployeeRowMapper.Result result = mapper.map(good);

    assertThat(result.errors()).isEmpty();
    EmployeeRequest request = result.request();
    assertThat(request.companyId()).isEqualTo(COMPANY);
    assertThat(request.unitId()).isEqualTo(UNIT);
    assertThat(request.managerId()).isEqualTo(MANAGER);
    assertThat(request.fullName()).isEqualTo("Nguyễn Văn An");
    assertThat(request.gender()).isEqualTo(Gender.MALE);
    assertThat(request.dateOfBirth()).isEqualTo(LocalDate.of(1990, 5, 1));
    assertThat(request.hireDate()).isEqualTo(LocalDate.of(2024, 1, 2));
    assertThat(request.emergencyContact()).isNull();
  }

  @Test
  void rejectsXxeWorkbookSafely(@TempDir Path tempDir) throws IOException {
    String sentinel = "XXE_SENTINEL_EMPLOYEE_045";
    Path externalFile = tempDir.resolve("external.txt");
    Files.writeString(externalFile, sentinel, StandardCharsets.UTF_8);
    byte[] base =
        workbook(
            ImportColumn.titles(),
            row("Nguyễn Văn An", "01/05/1990", "Nam", "001090000001", "0912345678"));
    byte[] xxe = injectXxe(base, externalFile.toUri().toString());

    assertThatThrownBy(() -> EmployeeSheetParser.parse(new ByteArrayInputStream(xxe)))
        .isInstanceOfSatisfying(
            BusinessException.class,
            ex -> {
              assertThat(ex.getErrorCode().code()).isEqualTo("EMPLOYEE_IMPORT_FILE");
              assertThat(ex.getMessage()).doesNotContain(sentinel);
            });
  }

  @Test
  void errorReportEscapesFormulaInjection() throws IOException {
    byte[] report =
        ImportWorkbooks.errorReport(
            List.of(
                new ImportCellError(2, "=Họ tên", "+cmd|' /C calc'!A0"),
                new ImportCellError(3, "-CCCD", "@invalid"),
                new ImportCellError(4, "\t=1", "\r+2"),
                new ImportCellError(5, "Email", "Sai định dạng email")));

    try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(report))) {
      Sheet sheet = wb.getSheetAt(0);
      assertThat(sheet.getRow(1).getCell(1).getStringCellValue()).isEqualTo("'=Họ tên");
      assertThat(sheet.getRow(1).getCell(2).getStringCellValue()).isEqualTo("'+cmd|' /C calc'!A0");
      assertThat(sheet.getRow(2).getCell(1).getStringCellValue()).isEqualTo("'-CCCD");
      assertThat(sheet.getRow(2).getCell(2).getStringCellValue()).isEqualTo("'@invalid");
      assertThat(sheet.getRow(3).getCell(1).getStringCellValue()).isEqualTo("'\t=1");
      assertThat(sheet.getRow(3).getCell(2).getStringCellValue()).isEqualTo("'\r+2");
      assertThat(sheet.getRow(4).getCell(1).getStringCellValue()).isEqualTo("Email");
      assertThat(sheet.getRow(4).getCell(2).getStringCellValue()).isEqualTo("Sai định dạng email");
    }
  }

  // ---------------------------------------------------------------- helpers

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

  private static String[] row(
      String name, String born, String gender, String nationalId, String phone) {
    String[] values = new String[ImportColumn.values().length];
    Arrays.fill(values, "");
    values[ImportColumn.FULL_NAME.ordinal()] = name;
    values[ImportColumn.DATE_OF_BIRTH.ordinal()] = born;
    values[ImportColumn.GENDER.ordinal()] = gender;
    values[ImportColumn.NATIONAL_ID.ordinal()] = nationalId;
    values[ImportColumn.PHONE.ordinal()] = phone;
    values[ImportColumn.EMAIL.ordinal()] = name.hashCode() + "@example.com";
    values[ImportColumn.HIRE_DATE.ordinal()] = "02/01/2024";
    values[ImportColumn.UNIT_CODE.ordinal()] = "DEV";
    values[ImportColumn.JOB_TITLE.ordinal()] = "Nhân viên";
    return values;
  }

  private static void assertCode(byte[] file, String code) {
    assertThatThrownBy(() -> EmployeeSheetParser.parse(new ByteArrayInputStream(file)))
        .isInstanceOfSatisfying(
            BusinessException.class, e -> assertThat(e.getErrorCode().code()).isEqualTo(code));
  }

  private static byte[] workbook(String[]... rows) {
    try (XSSFWorkbook wb = new XSSFWorkbook()) {
      Sheet sheet = wb.createSheet("Hồ sơ");
      header(sheet, rows[0]);
      for (int r = 1; r < rows.length; r++) {
        Row row = sheet.createRow(r);
        for (int c = 0; c < rows[r].length; c++) {
          row.createCell(c).setCellValue(rows[r][c]);
        }
      }
      return bytes(wb);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static void header(Sheet sheet, String... titles) {
    Row header = sheet.createRow(0);
    for (int c = 0; c < titles.length; c++) {
      header.createCell(c).setCellValue(titles[c]);
    }
  }

  private static byte[] bytes(XSSFWorkbook wb) throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    wb.write(out);
    return out.toByteArray();
  }
}
