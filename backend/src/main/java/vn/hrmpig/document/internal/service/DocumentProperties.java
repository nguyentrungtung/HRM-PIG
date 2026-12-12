package vn.hrmpig.document.internal.service;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Configuration for Garage S3 storage, ClamAV scanning, and document expiry reminders. */
@ConfigurationProperties(prefix = "app.document")
public record DocumentProperties(
    S3 s3, ClamAv clamav, int expiryNoticeDays, String expiryScanCron) {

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
