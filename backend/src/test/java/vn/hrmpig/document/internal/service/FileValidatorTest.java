package vn.hrmpig.document.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import vn.hrmpig.shared.BusinessException;

class FileValidatorTest {

  private final FileValidator validator = new FileValidator();

  @Test
  void acceptsValidPdfAtMaxBoundary() {
    byte[] pdf = new byte[FileValidator.MAX_SIZE_BYTES];
    byte[] header = "%PDF-1.7\n".getBytes(StandardCharsets.US_ASCII);
    System.arraycopy(header, 0, pdf, 0, header.length);

    FileValidator.ValidatedFile result = validator.validate("../bang-cap.pdf", pdf);

    assertThat(result.contentType()).isEqualTo("application/pdf");
    assertThat(result.safeFilename()).isEqualTo("bang-cap.pdf");
    assertThat(result.previewable()).isTrue();
  }

  @Test
  void acceptsValidDocxByZipContent() throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    try (ZipOutputStream zip = new ZipOutputStream(out)) {
      zip.putNextEntry(new ZipEntry("[Content_Types].xml"));
      zip.write("<Types/>".getBytes(StandardCharsets.UTF_8));
      zip.closeEntry();
      zip.putNextEntry(new ZipEntry("word/document.xml"));
      zip.write("<document/>".getBytes(StandardCharsets.UTF_8));
      zip.closeEntry();
    }

    FileValidator.ValidatedFile result = validator.validate("hop-dong.docx", out.toByteArray());

    assertThat(result.contentType())
        .isEqualTo("application/vnd.openxmlformats-officedocument.wordprocessingml.document");
    assertThat(result.previewable()).isFalse();
  }

  @Test
  void rejectsOversizedFile() {
    byte[] oversized = new byte[FileValidator.MAX_SIZE_BYTES + 1];
    oversized[0] = '%';
    oversized[1] = 'P';
    oversized[2] = 'D';
    oversized[3] = 'F';
    oversized[4] = '-';

    assertThatThrownBy(() -> validator.validate("big.pdf", oversized))
        .isInstanceOf(BusinessException.class)
        .extracting(ex -> ((BusinessException) ex).getErrorCode())
        .isEqualTo(DocumentErrorCode.DOC_FILE_TOO_LARGE);
  }

  @Test
  void rejectsEmptyFile() {
    assertThatThrownBy(() -> validator.validate("empty.pdf", new byte[0]))
        .isInstanceOf(BusinessException.class)
        .extracting(ex -> ((BusinessException) ex).getErrorCode())
        .isEqualTo(DocumentErrorCode.DOC_EMPTY_FILE);
  }

  @Test
  void rejectsSpoofedExtension() {
    byte[] exeBytes = new byte[] {'M', 'Z', 0x00, 0x01, 0x02, 0x03, 0x04, 0x05};

    assertThatThrownBy(() -> validator.validate("fake.pdf", exeBytes))
        .isInstanceOf(BusinessException.class)
        .extracting(ex -> ((BusinessException) ex).getErrorCode())
        .isEqualTo(DocumentErrorCode.DOC_UNSUPPORTED_TYPE);
  }
}
