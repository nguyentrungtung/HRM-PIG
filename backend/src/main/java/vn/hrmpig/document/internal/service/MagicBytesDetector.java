package vn.hrmpig.document.internal.service;

import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import vn.hrmpig.shared.BusinessException;

/**
 * Detects allowed MIME types from a file's content (BR-22, TASK-063): fixed headers ({@link
 * FileSignature}), office files inside ZIP containers ({@link ZipContentDetector}) and, for {@code
 * .txt}/{@code .csv} only, plain-text content. Reads at most {@value #HEADER_BYTES} bytes, except a
 * ZIP office file whose entries are walked as a stream.
 */
final class MagicBytesDetector {

  static final String ALLOWED_FORMATS =
      "PDF, JPG, PNG, HEIC/HEIF, WEBP, GIF, BMP, TIFF, DOC, DOCX, XLS, XLSX, PPT, PPTX, ODT, ODS,"
          + " ODP, RTF, TXT, CSV, ZIP, RAR, 7Z";

  private static final int HEADER_BYTES = 64 * 1024;
  private static final byte[] ZIP_MAGIC = FileSignature.hex("504b0304");
  private static final Map<String, String> TEXT_BY_EXT =
      Map.of("txt", "text/plain", "csv", "text/csv");

  private MagicBytesDetector() {}

  static String detect(UploadSource source, String ext) {
    byte[] head = readHead(source);
    String mime = FileSignature.match(head, ext);
    if (mime == null && FileSignature.startsAt(head, 0, ZIP_MAGIC)) {
      mime = "zip".equals(ext) ? "application/zip" : ZipContentDetector.detect(source);
    }
    if (mime == null && TEXT_BY_EXT.containsKey(ext) && isPlainText(head)) {
      mime = TEXT_BY_EXT.get(ext);
    }
    if (mime == null) {
      throw new BusinessException(
          DocumentErrorCode.DOC_UNSUPPORTED_TYPE,
          "Unsupported file format; allowed: " + ALLOWED_FORMATS);
    }
    return mime;
  }

  private static byte[] readHead(UploadSource source) {
    try (InputStream in = source.open()) {
      return in.readNBytes(HEADER_BYTES);
    } catch (IOException ex) {
      throw new BusinessException(DocumentErrorCode.DOC_EMPTY_FILE, "Could not read uploaded file");
    }
  }

  /** No NUL or other control bytes besides tab, line feed, form feed and carriage return. */
  private static boolean isPlainText(byte[] head) {
    if (head.length == 0) {
      return false;
    }
    for (byte b : head) {
      int c = b & 0xFF;
      boolean control = c < 0x20 && c != '\t' && c != '\n' && c != '\r' && c != '\f';
      if (control || c == 0x7F) {
        return false;
      }
    }
    return true;
  }
}
