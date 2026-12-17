package vn.hrmpig.attendance.internal.service.punch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import vn.hrmpig.attendance.internal.entity.AttendanceImportMapping;
import vn.hrmpig.attendance.internal.entity.AttendanceImportMapping.ImportMappingSpec;
import vn.hrmpig.attendance.internal.service.punch.TimekeeperFileParser.ParsedRow;
import vn.hrmpig.shared.BusinessException;

/** SEC-14 (TASK-045 TC-07): zip bomb, XXE and row-limit protection on timekeeper imports. */
class TimekeeperFileParserTest {

  private static final int MAX_ROWS = 50_000;

  @Test
  void rejectsZipBombXxeAndExcessRows(@TempDir Path tempDir) throws IOException {
    AttendanceImportMapping mapping = singleColumnMapping();

    // 1. Zip bomb exceeding WorkbookGuard.MAX_INFLATED_BYTES (40 MB)
    byte[] bomb = zipBomb(42);
    assertThatThrownBy(
            () -> TimekeeperFileParser.parse("bomb.xlsx", new ByteArrayInputStream(bomb), mapping))
        .isInstanceOfSatisfying(
            BusinessException.class,
            ex -> {
              assertThat(ex.getErrorCode().code()).isEqualTo("ATT_INVALID_IMPORT_FILE");
              assertThat(ex.getMessage()).contains("expands");
            });

    // 2. XXE payload inside xl/worksheets/sheet1.xml must be refused without resolving external
    // file
    String sentinel = "XXE_SENTINEL_TIMEKEEPER_045";
    Path externalFile = tempDir.resolve("external.txt");
    Files.writeString(externalFile, sentinel, StandardCharsets.UTF_8);
    byte[] xxeXlsx = injectXxe(validXlsx(1), externalFile.toUri().toString());
    assertThatThrownBy(() ->
            TimekeeperFileParser.parse("xxe.xlsx", new ByteArrayInputStream(xxeXlsx), mapping))
        .isInstanceOfSatisfying(
            BusinessException.class,
            ex -> {
              assertThat(ex.getErrorCode().code()).isEqualTo("ATT_INVALID_IMPORT_FILE");
              assertThat(ex.getMessage()).doesNotContain(sentinel);
            });

    // 3. CSV exceeding MAX_ROWS (50,000) is refused cleanly
    byte[] oversizedCsv = csvWithRows(MAX_ROWS + 1);
    assertThatThrownBy(() ->
            TimekeeperFileParser.parse("many.csv", new ByteArrayInputStream(oversizedCsv), mapping))
        .isInstanceOfSatisfying(
            BusinessException.class,
            ex -> {
              assertThat(ex.getErrorCode().code()).isEqualTo("ATT_INVALID_IMPORT_FILE");
              assertThat(ex.getMessage()).contains("50000");
            });

    // 4. XLSX exceeding MAX_ROWS (50,000) is refused cleanly
    byte[] oversizedXlsx = streamingXlsxWithRows(MAX_ROWS + 1);
    assertThatThrownBy(() ->
            TimekeeperFileParser.parse(
                "many.xlsx", new ByteArrayInputStream(oversizedXlsx), mapping))
        .isInstanceOfSatisfying(
            BusinessException.class,
            ex -> {
              assertThat(ex.getErrorCode().code()).isEqualTo("ATT_INVALID_IMPORT_FILE");
              assertThat(ex.getMessage()).contains("50000");
            });
  }

  @Test
  void parsesValidXlsxAndCsvAtBoundary() throws IOException {
    AttendanceImportMapping mapping = singleColumnMapping();

    List<ParsedRow> xlsxRows =
        TimekeeperFileParser.parse("ok.xlsx", new ByteArrayInputStream(validXlsx(2)), mapping);
    assertThat(xlsxRows).hasSize(2);
    assertThat(xlsxRows.get(0).attendanceCode()).isEqualTo("MCC001");
    assertThat(xlsxRows.get(0).error()).isNull();

    byte[] boundaryCsv = csvWithRows(MAX_ROWS);
    List<ParsedRow> csvRows =
        TimekeeperFileParser.parse("max.csv", new ByteArrayInputStream(boundaryCsv), mapping);
    assertThat(csvRows).hasSize(MAX_ROWS);
    assertThat(csvRows.get(0).attendanceCode()).isEqualTo("MCC001");
    assertThat(csvRows.get(MAX_ROWS - 1).attendanceCode()).isEqualTo("MCC" + MAX_ROWS);
  }

  private static AttendanceImportMapping singleColumnMapping() {
    return new AttendanceImportMapping(
        UUID.randomUUID(),
        UUID.randomUUID(),
        new ImportMappingSpec(
            "Default", "Code", "SINGLE", "Time", "yyyy-MM-dd HH:mm:ss", null, null, null, null, 1));
  }

  private static byte[] validXlsx(int rowCount) throws IOException {
    try (XSSFWorkbook wb = new XSSFWorkbook();
        ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      Sheet sheet = wb.createSheet("Punches");
      Row header = sheet.createRow(0);
      header.createCell(0).setCellValue("Code");
      header.createCell(1).setCellValue("Time");
      for (int i = 1; i <= rowCount; i++) {
        Row row = sheet.createRow(i);
        row.createCell(0).setCellValue("MCC" + String.format("%03d", i));
        row.createCell(1).setCellValue("2026-12-01 08:00:00");
      }
      wb.write(out);
      return out.toByteArray();
    }
  }

  private static byte[] streamingXlsxWithRows(int rowCount) throws IOException {
    try (SXSSFWorkbook wb = new SXSSFWorkbook(200);
        ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      Sheet sheet = wb.createSheet("Punches");
      Row header = sheet.createRow(0);
      header.createCell(0).setCellValue("Code");
      header.createCell(1).setCellValue("Time");
      for (int i = 1; i <= rowCount; i++) {
        Row row = sheet.createRow(i);
        row.createCell(0).setCellValue("M" + i);
        row.createCell(1).setCellValue("2026-12-01 08:00:00");
      }
      wb.write(out);
      return out.toByteArray();
    }
  }

  private static byte[] csvWithRows(int rowCount) {
    StringBuilder sb = new StringBuilder(rowCount * 32);
    sb.append("Code,Time\n");
    for (int i = 1; i <= rowCount; i++) {
      sb.append("MCC").append(String.format("%03d", i)).append(",2026-12-01 08:00:00\n");
    }
    return sb.toString().getBytes(StandardCharsets.UTF_8);
  }

  private static byte[] zipBomb(int megabytes) throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    try (ZipOutputStream zip = new ZipOutputStream(out)) {
      zip.putNextEntry(new ZipEntry("xl/worksheets/sheet1.xml"));
      byte[] chunk = new byte[1024 * 1024];
      for (int i = 0; i < megabytes; i++) {
        zip.write(chunk);
      }
      zip.closeEntry();
    }
    return out.toByteArray();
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
}
