package vn.hrmpig.employee.internal.service.importing;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import javax.xml.parsers.ParserConfigurationException;
import org.apache.poi.openxml4j.exceptions.OpenXML4JException;
import org.apache.poi.openxml4j.opc.OPCPackage;
import org.apache.poi.openxml4j.opc.PackageAccess;
import org.apache.poi.util.XMLHelper;
import org.apache.poi.xssf.eventusermodel.ReadOnlySharedStringsTable;
import org.apache.poi.xssf.eventusermodel.XSSFReader;
import org.apache.poi.xssf.eventusermodel.XSSFSheetXMLHandler;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.XMLReader;
import vn.hrmpig.employee.internal.service.EmployeeErrorCode;
import vn.hrmpig.shared.BusinessException;

/**
 * Reads the first sheet of an import file (US-06): checks the header row against the template (AC3)
 * and returns the non-blank data rows. Cell checks are {@link EmployeeRowMapper}'s.
 *
 * <p>Hostile files are bounded before POI sees them: the upload is at most {@link #MAX_FILE_BYTES},
 * every zip entry inflates to at most 64 MB and all of them together to at most 160 MB. The sheet
 * is streamed (SAX), never built in memory, and reading stops past {@link #MAX_ROWS} data rows or
 * {@link SheetRowCollector#MAX_PHYSICAL_ROWS} rows of any kind. Formula cells give their cached
 * result; nothing is evaluated.
 */
public final class EmployeeSheetParser {

  /** Most data rows one file may hold (US-06 data notes). */
  public static final int MAX_ROWS = 5000;

  /** Largest upload read. */
  public static final int MAX_FILE_BYTES = 10 * 1024 * 1024;

  private static final long MAX_ENTRY_BYTES = 64L * 1024 * 1024;
  private static final long MAX_TOTAL_BYTES = 160L * 1024 * 1024;
  private static final int BUFFER = 64 * 1024;

  private EmployeeSheetParser() {}

  /**
   * Parses an .xlsx stream.
   *
   * @param in the file
   * @return data rows in file order
   * @throws BusinessException EMPLOYEE_IMPORT_COLUMNS with {@code missingColumns}, or
   *     EMPLOYEE_IMPORT_FILE for an unreadable, empty or oversized file
   */
  public static List<ImportRow> parse(InputStream in) {
    final byte[] bytes = readBounded(in);
    checkInflatedSize(bytes);
    Path copy = null;
    try {
      copy = Files.createTempFile("employee-import", ".xlsx");
      Files.write(copy, bytes);
      return readFirstSheet(copy);
    } catch (IOException e) {
      throw fileError("Could not read the file");
    } finally {
      deleteQuietly(copy);
    }
  }

  private static byte[] readBounded(InputStream in) {
    try {
      byte[] bytes = in.readNBytes(MAX_FILE_BYTES + 1);
      if (bytes.length > MAX_FILE_BYTES) {
        throw fileError("The file is larger than 10 MB");
      }
      return bytes;
    } catch (IOException e) {
      throw fileError("Could not read the file");
    }
  }

  /** Inflates every entry once, counting bytes, so a zip bomb is refused before POI opens it. */
  private static void checkInflatedSize(byte[] bytes) {
    long total = 0;
    boolean anyEntry = false;
    byte[] buffer = new byte[BUFFER];
    try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
      for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
        anyEntry = true;
        total += inflatedSize(zip, buffer, MAX_TOTAL_BYTES - total);
      }
    } catch (IOException | IllegalArgumentException e) {
      throw notWorkbook();
    }
    if (!anyEntry) {
      throw notWorkbook();
    }
  }

  /** Bytes of the current entry; fails past {@link #MAX_ENTRY_BYTES} or the {@code budget} left. */
  private static long inflatedSize(ZipInputStream zip, byte[] buffer, long budget)
      throws IOException {
    long limit = Math.min(MAX_ENTRY_BYTES, budget);
    long size = 0;
    for (int n = zip.read(buffer); n > 0; n = zip.read(buffer)) {
      size += n;
      if (size > limit) {
        throw fileError("The workbook expands beyond the allowed size");
      }
    }
    return size;
  }

  private static List<ImportRow> readFirstSheet(Path file) {
    try (OPCPackage pkg = OPCPackage.open(file.toFile(), PackageAccess.READ)) {
      XSSFReader reader = new XSSFReader(pkg);
      XSSFReader.SheetIterator sheets = (XSSFReader.SheetIterator) reader.getSheetsData();
      if (!sheets.hasNext()) {
        throw fileError("The file has no sheet");
      }
      SheetRowCollector collector = new SheetRowCollector();
      XMLReader xml = XMLHelper.newXMLReader();
      xml.setContentHandler(
          new XSSFSheetXMLHandler(
              reader.getStylesTable(),
              null,
              new ReadOnlySharedStringsTable(pkg),
              collector,
              new IsoDateFormatter(),
              false));
      try (InputStream sheet = sheets.next()) {
        xml.parse(new InputSource(sheet));
      }
      return collector.rows();
    } catch (BusinessException e) {
      throw e;
    } catch (IOException
        | OpenXML4JException
        | SAXException
        | ParserConfigurationException
        | RuntimeException e) {
      // POI reports a non-OOXML or broken package as various runtime exceptions
      throw notWorkbook();
    }
  }

  private static void deleteQuietly(Path file) {
    if (file == null) {
      return;
    }
    try {
      Files.deleteIfExists(file);
    } catch (IOException ignored) {
      file.toFile().deleteOnExit();
    }
  }

  private static BusinessException notWorkbook() {
    return fileError("The file is not an .xlsx workbook");
  }

  static BusinessException fileError(String detail) {
    return new BusinessException(EmployeeErrorCode.IMPORT_FILE, detail);
  }
}
