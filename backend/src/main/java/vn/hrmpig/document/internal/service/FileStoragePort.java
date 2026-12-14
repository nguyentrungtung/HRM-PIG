package vn.hrmpig.document.internal.service;

import java.io.InputStream;
import java.util.Optional;

/** Object storage port for employee documents (Garage S3, ADR-0006 & ADR-0018). */
public interface FileStoragePort {

  /** Returns the default S3 bucket name for employee documents. */
  String defaultBucket();

  /**
   * Stores {@code length} bytes read from {@code content} at {@code bucket}/{@code key} without
   * buffering the whole object (TASK-063); the caller closes the stream.
   */
  void put(String bucket, String key, String contentType, InputStream content, long length);

  /** Reads object bytes from {@code bucket}/{@code key} (small objects only). */
  byte[] get(String bucket, String key);

  /** Opens a stream over object {@code bucket}/{@code key}; the caller closes it. */
  InputStream open(String bucket, String key);

  /** Deletes object {@code bucket}/{@code key} if present. */
  void delete(String bucket, String key);

  /**
   * Returns a short-lived presigned GET URL when a public S3 endpoint is configured, or empty when
   * downloads should stream through the backend {@code /content} endpoint.
   */
  Optional<String> presignedGetUrl(String bucket, String key, String filename, String contentType);
}
