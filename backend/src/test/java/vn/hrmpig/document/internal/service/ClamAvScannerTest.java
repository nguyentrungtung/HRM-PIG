package vn.hrmpig.document.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;
import vn.hrmpig.shared.BusinessException;

class ClamAvScannerTest {

  @Test
  void passesWhenClamdRepliesOk() throws Exception {
    try (ServerSocket server = new ServerSocket(0)) {
      Thread responder = startMockClamd(server, "stream: OK\0");
      DocumentProperties props = propertiesForPort(server.getLocalPort(), true);
      ClamAvScanner scanner = new ClamAvScanner(props);

      assertThatCode(() -> scanner.scan("safe.pdf", stream("%PDF-1.7"))).doesNotThrowAnyException();
      responder.join(2000);
    }
  }

  @Test
  void detectsVirusFound() throws Exception {
    try (ServerSocket server = new ServerSocket(0)) {
      Thread responder = startMockClamd(server, "stream: Eicar-Test-Signature FOUND\0");
      DocumentProperties props = propertiesForPort(server.getLocalPort(), true);
      ClamAvScanner scanner = new ClamAvScanner(props);

      assertThatThrownBy(() -> scanner.scan("eicar.pdf", stream("X5O!P%@AP")))
          .isInstanceOf(BusinessException.class)
          .extracting(ex -> ((BusinessException) ex).getErrorCode())
          .isEqualTo(DocumentErrorCode.DOC_VIRUS_DETECTED);
      responder.join(2000);
    }
  }

  @Test
  void failsClosedWhenClamdUnavailable() throws Exception {
    int closedPort;
    try (ServerSocket server = new ServerSocket(0)) {
      closedPort = server.getLocalPort();
    }
    DocumentProperties props = propertiesForPort(closedPort, true);
    ClamAvScanner scanner = new ClamAvScanner(props);

    assertThatThrownBy(() -> scanner.scan("a.pdf", stream("%PDF-1.7")))
        .isInstanceOf(BusinessException.class)
        .extracting(ex -> ((BusinessException) ex).getErrorCode())
        .isEqualTo(DocumentErrorCode.DOC_VIRUS_SCAN_UNAVAILABLE);
  }

  @Test
  void streamsInChunks() throws Exception {
    int size = 5 * 1024 * 1024 + 123;
    try (ServerSocket server = new ServerSocket(0)) {
      List<Integer> chunks = new CopyOnWriteArrayList<>();
      Thread responder = startMockClamd(server, "stream: OK\0", chunks);
      ClamAvScanner scanner = new ClamAvScanner(propertiesForPort(server.getLocalPort(), true));

      scanner.scan("lon.pdf", new ByteArrayInputStream(new byte[size]));
      responder.join(5000);

      assertThat(chunks).allMatch(len -> len > 0 && len <= 64 * 1024);
      assertThat(chunks.stream().mapToLong(Integer::longValue).sum()).isEqualTo(size);
    }
  }

  private static InputStream stream(String text) {
    return new ByteArrayInputStream(text.getBytes(StandardCharsets.US_ASCII));
  }

  private static Thread startMockClamd(ServerSocket server, String reply) {
    return startMockClamd(server, reply, new CopyOnWriteArrayList<>());
  }

  private static Thread startMockClamd(ServerSocket server, String reply, List<Integer> chunks) {
    Thread thread =
        new Thread(() -> {
          try (Socket client = server.accept();
              DataInputStream in = new DataInputStream(client.getInputStream())) {
            byte[] cmd = new byte[10]; // "zINSTREAM\0"
            in.readFully(cmd);
            while (true) {
              int chunkLen = in.readInt();
              if (chunkLen == 0) {
                break;
              }
              chunks.add(chunkLen);
              in.readNBytes(chunkLen);
            }
            client.getOutputStream().write(reply.getBytes(StandardCharsets.US_ASCII));
            client.getOutputStream().flush();
          } catch (IOException ignored) {
            // test cleanup
          }
        });
    thread.setDaemon(true);
    thread.start();
    return thread;
  }

  private static DocumentProperties propertiesForPort(int port, boolean enabled) {
    return new DocumentProperties(
        new DocumentProperties.S3(
            "http://localhost:3900", "", "garage", "key", "secret", "employee-docs", 300),
        new DocumentProperties.ClamAv(enabled, "127.0.0.1", port, 3000),
        null,
        30,
        "0 0 8 * * *");
  }
}
