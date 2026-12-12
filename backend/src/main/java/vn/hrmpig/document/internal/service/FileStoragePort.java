package vn.hrmpig.document.internal.service;

import java.util.Optional;

/** Object storage port for employee documents (Garage S3, ADR-0006 & ADR-0018). */
interface FileStoragePort {

  String defaultBucket();

  void put(String bucket, String key, String contentType, byte[] bytes);

  byte[] get(String bucket, String key);

  void delete(String bucket, String key);

  /**
   * Returns a short-lived presigned GET URL when a public S3 endpoint is configured, or empty when
   * downloads should stream through the backend {@code /content} endpoint.
   */
  Optional<String> presignedGetUrl(String bucket, String key, String filename, String contentType);
}
