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
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpStatus;
import vn.hrmpig.attendance.internal.entity.AttendanceImportMapping;
import vn.hrmpig.attendance.internal.entity.AttendanceImportMapping.ImportMappingSpec;
import vn.hrmpig.attendance.internal.service.punch.TimekeeperFileParser.ParsedRow;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.support.ExcelSecurityFixtures;

/** SEC-14 (TASK-045 TC-07): zip bomb, corrupted ZIP, XXE and row-limit protection. */
class TimekeeperFileParserTest {

  private static final int MAX_ROWS = 50_000;

  @Test
  void rejectsZipBombXxeAndExcessRows(@TempDir Path tempDir) throws IOException {
    AttendanceImportMapping mapping = singleColumnMapping();

    // 1. Zip bomb exceeding WorkbookGuard.MAX_INFLATED_BYTES (40 MB) -> 422
    byte[] bomb = ExcelSecurityFixtures.zipBomb(42);
    assertUnprocessable("bomb.xlsx", bomb, mapping, "expands");

    // 2. Altered early local-header CRC before a zip bomb & corrupted entry payload fail closed
    byte[] badLocalHeaderBomb = ExcelSecurityFixtures.corruptedEarlyCrcZip(42);
    assertUnprocessable("bad-local-crc-bomb.xlsx", badLocalHeaderBomb, mapping, "corrupt");
    byte[] badPayload = ExcelSecurityFixtures.corruptedEntryPayloadZip();
    assertUnprocessable("bad-payload.xlsx", badPayload, mapping, "corrupt");

    // 3. XXE payload inside xl/worksheets/sheet1.xml refused without resolving external file -> 422
    String sentinel = "XXE_SENTINEL_TIMEKEEPER_045";
    Path externalFile = tempDir.resolve("external.txt");
    Files.writeString(externalFile, sentinel, StandardCharsets.UTF_8);
    byte[] xxeXlsx =
        ExcelSecurityFixtures.injectXxe(buildXlsx(1, false), externalFile.toUri().toString());
    assertThatThrownBy(() ->
            TimekeeperFileParser.parse("xxe.xlsx", new ByteArrayInputStream(xxeXlsx), mapping))
        .isInstanceOfSatisfying(
            BusinessException.class,
            ex -> {
              assertThat(ex.getErrorCode().code()).isEqualTo("ATT_INVALID_IMPORT_FILE");
              assertThat(ex.getErrorCode().status()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
              assertThat(ex.getMessage()).doesNotContain(sentinel);
            });

    // 4. CSV exceeding MAX_ROWS (50,000) is refused cleanly -> 422
    assertUnprocessable("many.csv", csvWithRows(MAX_ROWS + 1), mapping, "50000");

    // 5. XLSX exceeding MAX_ROWS (50,000) is refused cleanly -> 422
    assertUnprocessable("many.xlsx", buildXlsx(MAX_ROWS + 1, true), mapping, "50000");
  }

  @Test
  void parsesValidXlsxAndCsvAtBoundary() throws IOException {
    AttendanceImportMapping mapping = singleColumnMapping();

    List<ParsedRow> xlsxRows =
        TimekeeperFileParser.parse(
            "ok.xlsx", new ByteArrayInputStream(buildXlsx(2, false)), mapping);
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

  private static void assertUnprocessable(
      String fileName, byte[] payload, AttendanceImportMapping mapping, String expectedDetail) {
    assertThatThrownBy(
            () -> TimekeeperFileParser.parse(fileName, new ByteArrayInputStream(payload), mapping))
        .isInstanceOfSatisfying(
            BusinessException.class,
            ex -> {
              assertThat(ex.getErrorCode().code()).isEqualTo("ATT_INVALID_IMPORT_FILE");
              assertThat(ex.getErrorCode().status()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
              assertThat(ex.getMessage()).contains(expectedDetail);
            });
  }

  private static AttendanceImportMapping singleColumnMapping() {
    return new AttendanceImportMapping(
        UUID.randomUUID(),
        UUID.randomUUID(),
        new ImportMappingSpec(
            "Default", "Code", "SINGLE", "Time", "yyyy-MM-dd HH:mm:ss", null, null, null, null, 1));
  }

  private static byte[] buildXlsx(int rowCount, boolean streaming) throws IOException {
    try (Workbook wb = streaming ? new SXSSFWorkbook(200) : new XSSFWorkbook();
        ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      Sheet sheet = wb.createSheet("Punches");
      Row header = sheet.createRow(0);
      header.createCell(0).setCellValue("Code");
      header.createCell(1).setCellValue("Time");
      for (int i = 1; i <= rowCount; i++) {
        Row row = sheet.createRow(i);
        row.createCell(0).setCellValue(streaming ? "M" + i : "MCC" + String.format("%03d", i));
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
}
