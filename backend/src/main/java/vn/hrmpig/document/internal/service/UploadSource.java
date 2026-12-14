package vn.hrmpig.document.internal.service;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import org.springframework.web.multipart.MultipartFile;

/**
 * An uploaded file that can be read more than once without holding it in memory: a multipart file
 * is read from its temp file on disk (TASK-063), small attachments from a byte array.
 */
public interface UploadSource {

  /** Size of the file in bytes. */
  long size();

  /** Opens a new stream from the first byte; the caller closes it. */
  InputStream open() throws IOException;

  /** A source over {@code bytes} (small files, tests, demo data). */
  static UploadSource of(byte[] bytes) {
    byte[] data = bytes == null ? new byte[0] : bytes;
    return new UploadSource() {
      @Override
      public long size() {
        return data.length;
      }

      @Override
      public InputStream open() {
        return new ByteArrayInputStream(data);
      }
    };
  }

  /** A source over an uploaded multipart file (Spring keeps it in a temp file). */
  static UploadSource of(MultipartFile file) {
    return new UploadSource() {
      @Override
      public long size() {
        return file.getSize();
      }

      @Override
      public InputStream open() throws IOException {
        return file.getInputStream();
      }
    };
  }
}
