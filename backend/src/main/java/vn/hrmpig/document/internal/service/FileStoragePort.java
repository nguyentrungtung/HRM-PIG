package vn.hrmpig.document.internal.service;

import java.util.Optional;

/** Object storage port for employee documents (Garage S3, ADR-0006 & ADR-0018). */
public interface FileStoragePort {

  /** Returns the default S3 bucket name for employee documents. */
  String defaultBucket();

  /** Stores object bytes at {@code bucket}/{@code key}. */
  void put(String bucket, String key, String contentType, byte[] bytes);

  /** Reads object bytes from {@code bucket}/{@code key}. */
  byte[] get(String bucket, String key);

  /** Deletes object {@code bucket}/{@code key} if present. */
  void delete(String bucket, String key);

  /**
   * Returns a short-lived presigned GET URL when a public S3 endpoint is configured, or empty when
   * downloads should stream through the backend {@code /content} endpoint.
   */
  Optional<String> presignedGetUrl(String bucket, String key, String filename, String contentType);
}
