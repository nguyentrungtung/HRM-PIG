package vn.hrmpig.document.internal.service;

import java.io.IOException;
import java.io.InputStream;
import vn.hrmpig.shared.BusinessException;

/**
 * Streams an {@link UploadSource} through the virus scanner and into object storage (TASK-063),
 * opening a fresh stream for each step so the file is never held in memory.
 */
final class UploadSteps {

  private UploadSteps() {}

  /** Scans the whole file; fails closed like {@link VirusScannerPort#scan}. */
  static void scan(VirusScannerPort scanner, String filename, UploadSource source) {
    try (InputStream in = source.open()) {
      scanner.scan(filename, in);
    } catch (IOException ex) {
      throw unreadable(ex);
    }
  }

  /** Stores the whole file at {@code bucket}/{@code key}. */
  static void put(
      FileStoragePort storage, String bucket, String key, String contentType, UploadSource source) {
    try (InputStream in = source.open()) {
      storage.put(bucket, key, contentType, in, source.size());
    } catch (IOException ex) {
      throw unreadable(ex);
    }
  }

  private static BusinessException unreadable(IOException cause) {
    BusinessException ex =
        new BusinessException(DocumentErrorCode.DOC_EMPTY_FILE, "Could not read uploaded file");
    ex.initCause(cause);
    return ex;
  }
}
