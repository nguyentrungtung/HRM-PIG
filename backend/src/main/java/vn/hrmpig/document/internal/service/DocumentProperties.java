package vn.hrmpig.document.internal.service;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

/**
 * Configuration for Garage S3 storage, ClamAV scanning, the upload size limit (BR-22, TASK-063) and
 * document expiry reminders.
 */
@ConfigurationProperties(prefix = "app.document")
public record DocumentProperties(
    S3 s3, ClamAv clamav, DataSize maxFileSize, int expiryNoticeDays, String expiryScanCron) {

  /** Default upload limit per file (BR-22). */
  public static final DataSize DEFAULT_MAX_FILE_SIZE = DataSize.ofMegabytes(200);

  /** Falls back to {@link #DEFAULT_MAX_FILE_SIZE} when the limit is not configured. */
  public DocumentProperties {
    maxFileSize = maxFileSize == null ? DEFAULT_MAX_FILE_SIZE : maxFileSize;
  }

  /** S3 / Garage connection settings. */
  public record S3(
      String endpoint,
      String publicEndpoint,
      String region,
      String accessKey,
      String secretKey,
      String bucket,
      long presignTtlSeconds) {}

  /** ClamAV clamd TCP settings. */
  public record ClamAv(boolean enabled, String host, int port, int timeoutMs) {}
}
