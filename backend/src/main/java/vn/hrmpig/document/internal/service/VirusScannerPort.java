package vn.hrmpig.document.internal.service;

import java.io.InputStream;

/** Malware scanner port for uploaded files (ADR-0014). */
public interface VirusScannerPort {

  /**
   * Scans {@code content} as a stream (the caller opens and closes it); throws {@link
   * vn.hrmpig.shared.BusinessException} if a virus is detected or the scanner is unavailable
   * (fail-closed).
   */
  void scan(String filename, InputStream content);
}
