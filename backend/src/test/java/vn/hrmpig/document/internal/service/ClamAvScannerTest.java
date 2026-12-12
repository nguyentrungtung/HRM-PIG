package vn.hrmpig.document.internal.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.DataInputStream;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import vn.hrmpig.shared.BusinessException;

class ClamAvScannerTest {

  @Test
  void passesWhenClamdRepliesOk() throws Exception {
    try (ServerSocket server = new ServerSocket(0)) {
      Thread responder = startMockClamd(server, "stream: OK\0");
      DocumentProperties props = propertiesForPort(server.getLocalPort(), true);
      ClamAvScanner scanner = new ClamAvScanner(props);

      assertThatCode(() -> scanner.scan("safe.pdf", "%PDF-1.7".getBytes(StandardCharsets.US_ASCII)))
          .doesNotThrowAnyException();
      responder.join(2000);
    }
  }

  @Test
  void detectsVirusFound() throws Exception {
    try (ServerSocket server = new ServerSocket(0)) {
      Thread responder = startMockClamd(server, "stream: Eicar-Test-Signature FOUND\0");
      DocumentProperties props = propertiesForPort(server.getLocalPort(), true);
      ClamAvScanner scanner = new ClamAvScanner(props);

      assertThatThrownBy(
              () -> scanner.scan("eicar.pdf", "X5O!P%@AP".getBytes(StandardCharsets.US_ASCII)))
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

    assertThatThrownBy(() -> scanner.scan("a.pdf", "%PDF-1.7".getBytes(StandardCharsets.US_ASCII)))
        .isInstanceOf(BusinessException.class)
        .extracting(ex -> ((BusinessException) ex).getErrorCode())
        .isEqualTo(DocumentErrorCode.DOC_VIRUS_SCAN_UNAVAILABLE);
  }

  private static Thread startMockClamd(ServerSocket server, String reply) {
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
        30,
        "0 0 8 * * *");
  }
}
