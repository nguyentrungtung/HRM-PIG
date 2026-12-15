package vn.hrmpig.document.internal.service;

import jakarta.annotation.PreDestroy;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ContentDisposition;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;
import software.amazon.awssdk.core.checksums.ResponseChecksumValidation;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import vn.hrmpig.shared.BusinessException;

/**
 * S3-compatible object storage backed by Garage (ADR-0006, ADR-0018). Uses path-style access for
 * Garage compatibility.
 */
@Component
class GarageS3Storage implements FileStoragePort {

  private static final Logger LOG = LoggerFactory.getLogger(GarageS3Storage.class);

  private final DocumentProperties properties;
  private volatile S3Client client;
  private volatile S3Presigner presigner;

  GarageS3Storage(DocumentProperties properties) {
    this.properties = properties;
  }

  @Override
  public String defaultBucket() {
    return properties.s3().bucket();
  }

  @Override
  public void put(String bucket, String key, String contentType, InputStream content, long length) {
    try {
      s3Client()
          .putObject(
              PutObjectRequest.builder()
                  .bucket(bucket)
                  .key(key)
                  .contentType(contentType)
                  .contentLength(length)
                  .build(),
              RequestBody.fromInputStream(content, length));
    } catch (RuntimeException ex) {
      LOG.error("Failed to upload object {}/{} to Garage S3", bucket, key, ex);
      throw new BusinessException(
          DocumentErrorCode.DOC_STORAGE_ERROR, "Could not store document in file storage");
    }
  }

  @Override
  public byte[] get(String bucket, String key) {
    try {
      return s3Client()
          .getObjectAsBytes(GetObjectRequest.builder().bucket(bucket).key(key).build())
          .asByteArray();
    } catch (S3Exception ex) {
      if (ex.statusCode() == 404) {
        throw new BusinessException(DocumentErrorCode.DOC_NOT_FOUND, "Document file not found");
      }
      LOG.error("Failed to read object {}/{} from Garage S3", bucket, key, ex);
      throw new BusinessException(
          DocumentErrorCode.DOC_STORAGE_ERROR, "Could not read document from file storage");
    } catch (RuntimeException ex) {
      LOG.error("Failed to read object {}/{} from Garage S3", bucket, key, ex);
      throw new BusinessException(
          DocumentErrorCode.DOC_STORAGE_ERROR, "Could not read document from file storage");
    }
  }

  @Override
  public InputStream open(String bucket, String key) {
    try {
      return s3Client().getObject(GetObjectRequest.builder().bucket(bucket).key(key).build());
    } catch (S3Exception ex) {
      if (ex.statusCode() == 404) {
        throw new BusinessException(DocumentErrorCode.DOC_NOT_FOUND, "Document file not found");
      }
      LOG.error("Failed to open object {}/{} from Garage S3", bucket, key, ex);
      throw new BusinessException(
          DocumentErrorCode.DOC_STORAGE_ERROR, "Could not read document from file storage");
    } catch (RuntimeException ex) {
      LOG.error("Failed to open object {}/{} from Garage S3", bucket, key, ex);
      throw new BusinessException(
          DocumentErrorCode.DOC_STORAGE_ERROR, "Could not read document from file storage");
    }
  }

  @Override
  public void delete(String bucket, String key) {
    try {
      s3Client().deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(key).build());
    } catch (RuntimeException ex) {
      LOG.warn("Failed to delete object {}/{} from Garage S3", bucket, key, ex);
    }
  }

  @Override
  public Optional<String> presignedGetUrl(
      String bucket, String key, String filename, String contentType) {
    String publicEndpoint = properties.s3().publicEndpoint();
    if (publicEndpoint == null || publicEndpoint.isBlank()) {
      return Optional.empty();
    }
    try {
      GetObjectRequest getReq =
          GetObjectRequest.builder()
              .bucket(bucket)
              .key(key)
              .responseContentType(contentType)
              .responseContentDisposition(contentDisposition(filename, contentType))
              .build();
      GetObjectPresignRequest presignReq =
          GetObjectPresignRequest.builder()
              .signatureDuration(Duration.ofSeconds(properties.s3().presignTtlSeconds()))
              .getObjectRequest(getReq)
              .build();
      return Optional.of(s3Presigner().presignGetObject(presignReq).url().toString());
    } catch (RuntimeException ex) {
      LOG.warn("Presign failed for {}/{}, falling back to backend proxy", bucket, key, ex);
      return Optional.empty();
    }
  }

  private S3Client s3Client() {
    if (client == null) {
      synchronized (this) {
        if (client == null) {
          DocumentProperties.S3 s3 = properties.s3();
          client =
              S3Client.builder()
                  .endpointOverride(URI.create(s3.endpoint()))
                  .region(Region.of(s3.region()))
                  .credentialsProvider(credentialsProvider(s3))
                  .serviceConfiguration(
                      S3Configuration.builder().pathStyleAccessEnabled(true).build())
                  // SDK >= 2.30 sends aws-chunked bodies with a CRC32 trailer by default; Garage
                  // rejects them ("Invalid payload signature"), so checksums only when required.
                  .requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
                  .responseChecksumValidation(ResponseChecksumValidation.WHEN_REQUIRED)
                  .build();
        }
      }
    }
    return client;
  }

  private S3Presigner s3Presigner() {
    if (presigner == null) {
      synchronized (this) {
        if (presigner == null) {
          DocumentProperties.S3 s3 = properties.s3();
          presigner =
              S3Presigner.builder()
                  .endpointOverride(URI.create(s3.publicEndpoint()))
                  .region(Region.of(s3.region()))
                  .credentialsProvider(credentialsProvider(s3))
                  .serviceConfiguration(
                      S3Configuration.builder().pathStyleAccessEnabled(true).build())
                  .build();
        }
      }
    }
    return presigner;
  }

  private static StaticCredentialsProvider credentialsProvider(DocumentProperties.S3 s3) {
    String access =
        s3.accessKey() == null || s3.accessKey().isBlank() ? "dev-access" : s3.accessKey();
    String secret =
        s3.secretKey() == null || s3.secretKey().isBlank() ? "dev-secret" : s3.secretKey();
    return StaticCredentialsProvider.create(AwsBasicCredentials.create(access, secret));
  }

  private static String contentDisposition(String filename, String contentType) {
    ContentDisposition.Builder builder =
        FileValidator.isPreviewable(contentType)
            ? ContentDisposition.inline()
            : ContentDisposition.attachment();
    return builder.filename(filename, StandardCharsets.UTF_8).build().toString();
  }

  @PreDestroy
  void close() {
    if (client != null) {
      client.close();
    }
    if (presigner != null) {
      presigner.close();
    }
  }
}
