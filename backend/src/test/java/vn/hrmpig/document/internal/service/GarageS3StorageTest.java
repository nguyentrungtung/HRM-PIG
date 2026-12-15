package vn.hrmpig.document.internal.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Regression for TASK-064: Garage rejects uploads signed as aws-chunked with a CRC32 trailer (the
 * AWS SDK default since 2.30) with "Invalid payload signature". A fake S3 endpoint records the
 * upload request so the test can check how it was signed.
 */
class GarageS3StorageTest {

  private HttpServer server;
  private final AtomicReference<Headers> received = new AtomicReference<>();

  @BeforeEach
  void startFakeS3() throws IOException {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext(
        "/",
        exchange -> {
          received.set(exchange.getRequestHeaders());
          exchange.getRequestBody().readAllBytes();
          exchange.getResponseHeaders().add("ETag", "\"etag\"");
          exchange.sendResponseHeaders(200, -1);
          exchange.close();
        });
    server.start();
  }

  @AfterEach
  void stopFakeS3() {
    server.stop(0);
  }

  @Test
  void uploadIsSignedWithoutChecksumTrailer() {
    String endpoint = "http://127.0.0.1:" + server.getAddress().getPort();
    DocumentProperties properties =
        new DocumentProperties(
            new DocumentProperties.S3(endpoint, null, "garage", "key", "secret", "bucket", 60),
            null,
            null,
            30,
            null);
    GarageS3Storage storage = new GarageS3Storage(properties);
    byte[] body = "hello garage".getBytes(StandardCharsets.UTF_8);

    try {
      storage.put("bucket", "a/b.txt", "text/plain", new ByteArrayInputStream(body), body.length);
    } finally {
      storage.close();
    }

    Headers headers = received.get();
    assertThat(headers).isNotNull();
    assertThat(headers.getFirst("x-amz-trailer")).isNull();
    assertThat(headers.getFirst("x-amz-content-sha256")).doesNotContain("TRAILER");
  }
}
