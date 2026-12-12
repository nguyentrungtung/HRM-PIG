package vn.hrmpig.document.internal.service;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import vn.hrmpig.shared.BusinessException;

/** Detects allowed MIME types from file magic bytes and OOXML container entries (BR-22). */
final class MagicBytesDetector {

  private static final String MIME_PDF = "application/pdf";
  private static final String MIME_JPEG = "image/jpeg";
  private static final String MIME_PNG = "image/png";
  private static final String MIME_DOC = "application/msword";
  private static final String MIME_XLS = "application/vnd.ms-excel";
  private static final String MIME_DOCX =
      "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
  private static final String MIME_XLSX =
      "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

  private static final byte[] PDF_MAGIC = "%PDF-".getBytes(StandardCharsets.US_ASCII);
  private static final int[] PNG_MAGIC = {0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
  private static final int[] JPEG_MAGIC = {0xFF, 0xD8, 0xFF};
  private static final int[] OLE2_MAGIC = {0xD0, 0xCF, 0x11, 0xE0, 0xA1, 0xB1, 0x1A, 0xE1};
  private static final int[] ZIP_MAGIC = {0x50, 0x4B, 0x03, 0x04};

  private MagicBytesDetector() {}

  static String detect(byte[] bytes, String ext) {
    String fixed = detectFixedHeader(bytes, ext);
    if (fixed != null) {
      return fixed;
    }
    if (matchesPrefix(bytes, ZIP_MAGIC)) {
      String ooxml = detectOoxmlMime(bytes);
      if (ooxml != null) {
        return ooxml;
      }
    }
    throw new BusinessException(
        DocumentErrorCode.DOC_UNSUPPORTED_TYPE,
        "Unsupported file format; allowed: PDF, JPG, PNG, DOC, DOCX, XLS, XLSX");
  }

  private static String detectFixedHeader(byte[] bytes, String ext) {
    if (startsWith(bytes, PDF_MAGIC)) {
      return MIME_PDF;
    }
    if (matchesPrefix(bytes, PNG_MAGIC)) {
      return MIME_PNG;
    }
    if (matchesPrefix(bytes, JPEG_MAGIC)) {
      return MIME_JPEG;
    }
    if (matchesPrefix(bytes, OLE2_MAGIC)) {
      return ole2Mime(ext);
    }
    return null;
  }

  private static String ole2Mime(String ext) {
    if ("xls".equals(ext)) {
      return MIME_XLS;
    }
    return "doc".equals(ext) ? MIME_DOC : null;
  }

  private static String detectOoxmlMime(byte[] bytes) {
    boolean hasContentTypes = false;
    String officeMime = null;
    try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
      ZipEntry entry;
      while ((entry = zip.getNextEntry()) != null) {
        String name = entry.getName();
        if ("[Content_Types].xml".equals(name)) {
          hasContentTypes = true;
        } else if (officeMime == null) {
          officeMime = ooxmlTypeForEntry(name);
        }
        if (hasContentTypes && officeMime != null) {
          return officeMime;
        }
      }
    } catch (IOException ex) {
      return null;
    }
    return null;
  }

  private static String ooxmlTypeForEntry(String name) {
    if (name.startsWith("word/")) {
      return MIME_DOCX;
    }
    return name.startsWith("xl/") ? MIME_XLSX : null;
  }

  private static boolean startsWith(byte[] bytes, byte[] prefix) {
    if (bytes.length < prefix.length) {
      return false;
    }
    for (int i = 0; i < prefix.length; i++) {
      if (bytes[i] != prefix[i]) {
        return false;
      }
    }
    return true;
  }

  private static boolean matchesPrefix(byte[] bytes, int... expected) {
    if (bytes.length < expected.length) {
      return false;
    }
    for (int i = 0; i < expected.length; i++) {
      if ((bytes[i] & 0xFF) != expected[i]) {
        return false;
      }
    }
    return true;
  }
}
