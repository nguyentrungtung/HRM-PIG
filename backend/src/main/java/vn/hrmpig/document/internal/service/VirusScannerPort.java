package vn.hrmpig.document.internal.service;

/** Malware scanner port for uploaded files (ADR-0014). */
public interface VirusScannerPort {

  /**
   * Scans the uploaded bytes; throws {@link vn.hrmpig.shared.BusinessException} if a virus is
   * detected or the scanner is unavailable (fail-closed).
   */
  void scan(String filename, byte[] bytes);
}
