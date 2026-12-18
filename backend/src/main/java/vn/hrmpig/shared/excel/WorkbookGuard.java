package vn.hrmpig.shared.excel;

import java.io.IOException;
import java.io.InputStream;
import java.util.Enumeration;
import java.util.zip.CRC32;
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry;
import org.apache.commons.compress.archivers.zip.ZipFile;
import org.apache.commons.compress.utils.SeekableInMemoryByteChannel;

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
   * Inflates every central-directory entry once using Commons Compress (the same ZIP layer POI
   * uses), verifying each entry's CRC and stopping as soon as total bytes pass {@code max}. Fails
   * closed ({@code false}) when the input is empty, not a valid ZIP archive, has a corrupted entry
   * or CRC mismatch, or expands beyond {@code max}.
   *
   * @param bytes the uploaded {@code .xlsx} file
   * @param max most inflated bytes allowed
   * @return {@code true} only when the input is a readable ZIP archive whose entries inflate within
   *     {@code max}
   */
  public static boolean inflatesWithin(byte[] bytes, long max) {
    if (bytes == null || bytes.length == 0 || max < 0) {
      return false;
    }
    long total = 0;
    boolean anyEntry = false;
    byte[] buffer = new byte[BUFFER];
    try (ZipFile zip =
        ZipFile.builder().setSeekableByteChannel(new SeekableInMemoryByteChannel(bytes)).get()) {
      Enumeration<ZipArchiveEntry> entries = zip.getEntries();
      while (entries.hasMoreElements()) {
        anyEntry = true;
        long inflated = inflateEntry(zip, entries.nextElement(), buffer, max - total);
        if (inflated < 0) {
          return false;
        }
        total += inflated;
      }
    } catch (IOException | RuntimeException e) {
      return false;
    }
    return anyEntry;
  }

  private static long inflateEntry(
      ZipFile zip, ZipArchiveEntry entry, byte[] buffer, long remaining) throws IOException {
    long size = 0;
    CRC32 crc = new CRC32();
    try (InputStream in = zip.getInputStream(entry)) {
      if (in == null) {
        return -1;
      }
      for (int n = in.read(buffer); n > 0; n = in.read(buffer)) {
        crc.update(buffer, 0, n);
        size += n;
        if (size > remaining) {
          return -1;
        }
      }
    }
    if (entry.getCrc() != -1L && crc.getValue() != entry.getCrc()) {
      return -1;
    }
    return size;
  }
}
