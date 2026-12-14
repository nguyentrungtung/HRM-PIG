package vn.hrmpig.document.internal.service;

import java.util.Locale;
import java.util.Set;
import org.springframework.stereotype.Component;
import org.springframework.util.unit.DataSize;
import vn.hrmpig.shared.BusinessException;

/**
 * Validates uploaded files against the size limit and their content (magic bytes), never the
 * extension alone (BR-22, ADR-0006, ADR-0014, TASK-063). Reads from an {@link UploadSource} so a
 * large file is never held in memory.
 */
@Component
public class FileValidator {

  private static final int MAX_FILENAME_LENGTH = 200;
  private static final Set<String> PREVIEWABLE_TYPES =
      Set.of("application/pdf", "image/jpeg", "image/png", "image/webp", "image/gif");

  private final long maxBytes;

  FileValidator(DocumentProperties properties) {
    this.maxBytes = properties.maxFileSize().toBytes();
  }

  /** A validator with a fixed limit of {@code maxBytes} (tests, tools). */
  static FileValidator ofLimit(long maxBytes) {
    return new FileValidator(
        new DocumentProperties(null, null, DataSize.ofBytes(maxBytes), 0, null));
  }

  /** Validated metadata of an accepted file. */
  public record ValidatedFile(String safeFilename, String contentType, boolean previewable) {}

  /** Validates file size, filename and content of an in-memory file. */
  public ValidatedFile validate(String originalFilename, byte[] bytes) {
    return validate(originalFilename, UploadSource.of(bytes));
  }

  /** Validates file size, filename and content, reading only what detection needs. */
  public ValidatedFile validate(String originalFilename, UploadSource source) {
    if (source == null || source.size() <= 0) {
      throw new BusinessException(DocumentErrorCode.DOC_EMPTY_FILE, "Uploaded file is empty");
    }
    if (source.size() > maxBytes) {
      throw new BusinessException(
          DocumentErrorCode.DOC_FILE_TOO_LARGE,
          "File exceeds maximum size of " + maxBytes / (1024 * 1024) + " MB");
    }
    String safeName = sanitizeFilename(originalFilename);
    String mime = MagicBytesDetector.detect(source, extensionOf(safeName));
    return new ValidatedFile(safeName, mime, PREVIEWABLE_TYPES.contains(mime));
  }

  /** Maximum accepted size in bytes. */
  public long maxBytes() {
    return maxBytes;
  }

  /** Returns true when the MIME type can be previewed inline on the web (PDF and common images). */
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
