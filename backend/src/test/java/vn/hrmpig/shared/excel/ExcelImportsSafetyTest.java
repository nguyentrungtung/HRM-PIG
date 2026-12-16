package vn.hrmpig.shared.excel;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;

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
