package vn.hrmpig.document.internal.service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Tells office files inside a ZIP container apart by their entries (BR-22, TASK-063): OpenDocument
 * (first entry {@code mimetype}) and OOXML ({@code [Content_Types].xml} plus a {@code word/},
 * {@code xl/} or {@code ppt/} part). Walks the entries as a stream, never the whole file in memory.
 */
final class ZipContentDetector {

  private static final int MAX_ENTRIES = 10_000;
  private static final String ODF_PREFIX = "application/vnd.oasis.opendocument.";
  private static final Set<String> ODF_TYPES =
      Set.of(ODF_PREFIX + "text", ODF_PREFIX + "spreadsheet", ODF_PREFIX + "presentation");

  private ZipContentDetector() {}

  /** The office MIME type of the ZIP container, or null when it is not one. */
  static String detect(UploadSource source) {
    try (ZipInputStream zip = new ZipInputStream(source.open())) {
      ZipEntry first = zip.getNextEntry();
      if (first != null && "mimetype".equals(first.getName())) {
        String declared = new String(zip.readNBytes(100), StandardCharsets.US_ASCII).trim();
        return ODF_TYPES.contains(declared) ? declared : null;
      }
      return ooxml(zip, first);
    } catch (IOException ex) {
      return null;
    }
  }

  private static String ooxml(ZipInputStream zip, ZipEntry first) throws IOException {
    boolean hasContentTypes = false;
    String officeMime = null;
    ZipEntry entry = first;
    for (int seen = 0; entry != null && seen < MAX_ENTRIES; seen++) {
      String name = entry.getName();
      hasContentTypes |= "[Content_Types].xml".equals(name);
      officeMime = officeMime == null ? partType(name) : officeMime;
      if (hasContentTypes && officeMime != null) {
        return officeMime;
      }
      entry = zip.getNextEntry();
    }
    return null;
  }

  private static String partType(String name) {
    if (name.startsWith("word/")) {
      return "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
    }
    if (name.startsWith("xl/")) {
      return "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    }
    return name.startsWith("ppt/")
        ? "application/vnd.openxmlformats-officedocument.presentationml.presentation"
        : null;
  }
}
