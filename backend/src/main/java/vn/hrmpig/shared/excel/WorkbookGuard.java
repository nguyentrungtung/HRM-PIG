package vn.hrmpig.shared.excel;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.zip.ZipInputStream;

/**
 * Bounds what an uploaded .xlsx may expand to before POI builds it in memory: an xlsx is a zip, and
 * a small file just under POI's own ratio guard can still inflate to gigabytes of sheet XML.
 * Imports that read the whole workbook ({@code XSSFWorkbook}) check the file here first.
 */
public final class WorkbookGuard {

  /** Most bytes all entries of a workbook may inflate to (a real Wise Eye month is ~150 KB). */
  public static final long MAX_INFLATED_BYTES = 40L * 1024 * 1024;

  private static final int BUFFER = 64 * 1024;

  private WorkbookGuard() {}

  /**
   * Inflates every entry once, counting bytes, and stops as soon as the total passes {@code max}.
   * Bytes that are not a zip give true: POI refuses them with its own error.
   *
   * @param bytes the uploaded file
   * @param max most inflated bytes allowed
   * @return false when the workbook expands beyond {@code max}
   */
  public static boolean inflatesWithin(byte[] bytes, long max) {
    long total = 0;
    byte[] buffer = new byte[BUFFER];
    try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
      while (zip.getNextEntry() != null) {
        for (int n = zip.read(buffer); n > 0; n = zip.read(buffer)) {
          total += n;
          if (total > max) {
            return false;
          }
        }
      }
    } catch (IOException | IllegalArgumentException e) {
      return true;
    }
    return true;
  }
}
