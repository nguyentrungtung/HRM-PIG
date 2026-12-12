package vn.hrmpig.document.internal.service;

import java.util.Locale;
import java.util.Set;
import org.springframework.stereotype.Component;
import vn.hrmpig.shared.BusinessException;

/**
 * Validates uploaded files against the 20 MB limit and magic bytes (BR-22, ADR-0006, ADR-0014):
 * PDF, JPG, PNG, DOC, DOCX, XLS, XLSX.
 */
@Component
public class FileValidator {

  public static final int MAX_SIZE_BYTES = 20 * 1024 * 1024;
  private static final int MAX_FILENAME_LENGTH = 200;
  private static final Set<String> PREVIEWABLE_TYPES =
      Set.of("application/pdf", "image/jpeg", "image/png");

  /** Validated metadata of an accepted file. */
  public record ValidatedFile(String safeFilename, String contentType, boolean previewable) {}

  /** Validates file size, filename, and magic bytes. */
  public ValidatedFile validate(String originalFilename, byte[] bytes) {
    if (bytes == null || bytes.length == 0) {
      throw new BusinessException(DocumentErrorCode.DOC_EMPTY_FILE, "Uploaded file is empty");
    }
    if (bytes.length > MAX_SIZE_BYTES) {
      throw new BusinessException(
          DocumentErrorCode.DOC_FILE_TOO_LARGE, "File exceeds maximum size of 20 MB");
    }
    String safeName = sanitizeFilename(originalFilename);
    String mime = MagicBytesDetector.detect(bytes, extensionOf(safeName));
    return new ValidatedFile(safeName, mime, PREVIEWABLE_TYPES.contains(mime));
  }

  /** Returns true when the MIME type can be previewed inline on the web (PDF, JPG, PNG). */
  public static boolean isPreviewable(String contentType) {
    return contentType != null && PREVIEWABLE_TYPES.contains(contentType);
  }

  private static String sanitizeFilename(String raw) {
    if (raw == null || raw.isBlank()) {
      return "document";
    }
    String base = raw.replace('\\', '/');
    int slash = base.lastIndexOf('/');
    if (slash >= 0) {
      base = base.substring(slash + 1);
    }
    base = base.replaceAll("[\\r\\n\\t\\x00]", "_").trim();
    if (base.isEmpty() || ".".equals(base) || "..".equals(base)) {
      return "document";
    }
    return base.length() > MAX_FILENAME_LENGTH ? base.substring(0, MAX_FILENAME_LENGTH) : base;
  }

  private static String extensionOf(String filename) {
    int dot = filename.lastIndexOf('.');
    return dot < 0 ? "" : filename.substring(dot + 1).toLowerCase(Locale.ROOT);
  }
}
