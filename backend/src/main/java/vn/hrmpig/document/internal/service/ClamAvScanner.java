package vn.hrmpig.document.internal.service;

import java.io.BufferedOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import vn.hrmpig.shared.BusinessException;

/**
 * ClamAV {@code clamd} scanner speaking the {@code zINSTREAM} TCP protocol (ADR-0014). Streams the
 * file in 64 KB chunks (TASK-063), so clamd's {@code StreamMaxLength} must be at least the upload
 * limit. Fails closed when {@code clamd} is unreachable.
 */
@Component
class ClamAvScanner implements VirusScannerPort {

  private static final Logger LOG = LoggerFactory.getLogger(ClamAvScanner.class);
  private static final int CHUNK_SIZE = 64 * 1024;
  private static final byte[] INSTREAM_CMD = "zINSTREAM\0".getBytes(StandardCharsets.US_ASCII);

  private final DocumentProperties properties;

  ClamAvScanner(DocumentProperties properties) {
    this.properties = properties;
  }

  @Override
  public void scan(String filename, InputStream content) {
    DocumentProperties.ClamAv cfg = properties.clamav();
    if (!cfg.enabled()) {
      return;
    }
    String response = sendInstream(cfg, filename, content);
    verifyReply(filename, response);
  }

  private static String sendInstream(
      DocumentProperties.ClamAv cfg, String filename, InputStream content) {
    try (Socket socket = new Socket()) {
      socket.connect(new InetSocketAddress(cfg.host(), cfg.port()), cfg.timeoutMs());
      socket.setSoTimeout(cfg.timeoutMs());
      DataOutputStream out =
          new DataOutputStream(new BufferedOutputStream(socket.getOutputStream(), CHUNK_SIZE + 4));
      out.write(INSTREAM_CMD);
      byte[] chunk = new byte[CHUNK_SIZE];
      int len = content.readNBytes(chunk, 0, CHUNK_SIZE);
      while (len > 0) {
        out.writeInt(len);
        out.write(chunk, 0, len);
        len = content.readNBytes(chunk, 0, CHUNK_SIZE);
      }
      out.writeInt(0);
      out.flush();
      return readReply(socket.getInputStream());
    } catch (IOException ex) {
      LOG.error("ClamAV unavailable at {}:{} for {}", cfg.host(), cfg.port(), filename, ex);
      throw new BusinessException(
          DocumentErrorCode.DOC_VIRUS_SCAN_UNAVAILABLE,
          "Virus scanner is currently unavailable; upload rejected");
    }
  }

  private static void verifyReply(String filename, String response) {
    if (response.contains("FOUND")) {
      LOG.warn("Virus detected in uploaded file {}: {}", filename, response);
      throw new BusinessException(
          DocumentErrorCode.DOC_VIRUS_DETECTED, "Uploaded file contains malware and was rejected");
    }
    if (!response.contains("OK")) {
      LOG.error("Unexpected ClamAV response for {}: {}", filename, response);
      throw new BusinessException(
          DocumentErrorCode.DOC_VIRUS_SCAN_UNAVAILABLE, "Virus scan service error");
    }
  }

  private static String readReply(InputStream in) throws IOException {
    byte[] buf = new byte[512];
    int len = 0;
    while (len < buf.length) {
      int b = in.read();
      if (b < 0 || b == 0) {
        break;
      }
      buf[len++] = (byte) b;
    }
    return new String(buf, 0, len, StandardCharsets.US_ASCII).trim();
  }
}
