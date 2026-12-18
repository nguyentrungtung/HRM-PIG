package vn.hrmpig.document.internal.service;

import java.util.function.Consumer;
import java.util.function.Function;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Unified upload pipeline for document and attachment services: validates content, virus-scans via
 * ClamAV, and uploads to Garage S3 completely outside DB transactions, then persists metadata in a
 * short transaction with automatic S3 orphan cleanup on failure.
 */
@Component
class FileUploadPipeline {

  private final FileValidator validator;
  private final VirusScannerPort scanner;
  private final FileStoragePort storage;
  private final TransactionTemplate tx;

  FileUploadPipeline(
      FileValidator validator,
      VirusScannerPort scanner,
      FileStoragePort storage,
      TransactionTemplate tx) {
    this.validator = validator;
    this.scanner = scanner;
    this.storage = storage;
    this.tx = tx;
  }

  /** Executes {@code validate -> scan -> S3 put -> tx(persist)} with S3 cleanup on DB error. */
  <T> T execute(
      String originalFilename,
      UploadSource source,
      String storageKey,
      Function<UploadedObject, T> persistInTx) {
    return execute(originalFilename, source, null, storageKey, persistInTx);
  }

  /**
   * Executes {@code validate -> extraValidation -> scan -> S3 put -> tx(persist)} with S3 orphan
   * cleanup if the persistence transaction throws.
   */
  <T> T execute(
      String originalFilename,
      UploadSource source,
      Consumer<FileValidator.ValidatedFile> extraValidation,
      String storageKey,
      Function<UploadedObject, T> persistInTx) {
    FileValidator.ValidatedFile validated = validator.validate(originalFilename, source);
    if (extraValidation != null) {
      extraValidation.accept(validated);
    }
    UploadSteps.scan(scanner, validated.safeFilename(), source);
    String bucket = storage.defaultBucket();
    UploadSteps.put(storage, bucket, storageKey, validated.contentType(), source);
    UploadedObject uploaded =
        new UploadedObject(
            bucket, storageKey, validated.safeFilename(), validated.contentType(), source.size());
    try {
      return tx.execute(status -> persistInTx.apply(uploaded));
    } catch (RuntimeException ex) {
      deleteQuietly(bucket, storageKey, ex);
      throw ex;
    }
  }

  private void deleteQuietly(String bucket, String key, RuntimeException primary) {
    try {
      storage.delete(bucket, key);
    } catch (RuntimeException cleanupEx) {
      primary.addSuppressed(cleanupEx);
    }
  }

  /** Metadata of a file already scanned and stored in Garage S3, ready to persist in DB. */
  record UploadedObject(
      String bucket, String key, String safeFilename, String contentType, long sizeBytes) {}
}
