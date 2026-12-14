package vn.hrmpig.document.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import vn.hrmpig.document.internal.entity.LibraryDocumentVersion;
import vn.hrmpig.shared.BusinessException;

class FileValidatorTest {

  private static final long LIMIT = 200L * 1024 * 1024;

  private final FileValidator validator = FileValidator.ofLimit(LIMIT);

  @Test
  void enforcesConfiguredLimitAtBoundary() {
    byte[] pdfHeader = "%PDF-1.7\n".getBytes(StandardCharsets.US_ASCII);

    FileValidator.ValidatedFile result =
        validator.validate("../bang-cap.pdf", sized(pdfHeader, LIMIT));

    assertThat(result.contentType()).isEqualTo("application/pdf");
    assertThat(result.safeFilename()).isEqualTo("bang-cap.pdf");
    assertThat(result.previewable()).isTrue();
    assertThatThrownBy(() -> validator.validate("big.pdf", sized(pdfHeader, LIMIT + 1)))
        .isInstanceOf(BusinessException.class)
        .extracting(ex -> ((BusinessException) ex).getErrorCode())
        .isEqualTo(DocumentErrorCode.DOC_FILE_TOO_LARGE);
  }

  @Test
  void limitIsConfigurable() {
    FileValidator small = FileValidator.ofLimit(10);
    byte[] pdf = "%PDF-1.7 tiny".getBytes(StandardCharsets.US_ASCII);

    assertThatThrownBy(() -> small.validate("a.pdf", pdf))
        .isInstanceOf(BusinessException.class)
        .extracting(ex -> ((BusinessException) ex).getErrorCode())
        .isEqualTo(DocumentErrorCode.DOC_FILE_TOO_LARGE);
  }

  @Test
  void acceptsValidDocxByZipContent() throws IOException {
    byte[] docx = zip("[Content_Types].xml", "<Types/>", "word/document.xml", "<document/>");

    FileValidator.ValidatedFile result = validator.validate("hop-dong.docx", docx);

    assertThat(result.contentType())
        .isEqualTo("application/vnd.openxmlformats-officedocument.wordprocessingml.document");
    assertThat(result.previewable()).isFalse();
  }

  @ParameterizedTest(name = "{0} -> {1}")
  @CsvSource({
    "anh.heic, image/heic, 000000186674797068656963",
    "anh.heif, image/heif, 00000018667479706d696631",
    "anh.webp, image/webp, 524946462400000057454250",
    "anh.gif, image/gif, 474946383961",
    "anh.bmp, image/bmp, 424d36000000",
    "scan.tif, image/tiff, 49492a00",
    "scan.tiff, image/tiff, 4d4d002a",
    "thu.rtf, application/rtf, 7b5c727466315c616e7369",
    "kho.rar, application/vnd.rar, 526172211a0700",
    "kho.7z, application/x-7z-compressed, 377abcaf271c",
    "slide.ppt, application/vnd.ms-powerpoint, d0cf11e0a1b11ae1"
  })
  void acceptsNewFormatsByContent(String name, String mime, String hexHeader) {
    byte[] bytes = withPadding(hex(hexHeader));

    assertThat(validator.validate(name, bytes).contentType()).isEqualTo(mime);
  }

  @Test
  void acceptsNewZipBasedFormats() throws IOException {
    byte[] pptx = zip("[Content_Types].xml", "<Types/>", "ppt/presentation.xml", "<p/>");
    byte[] odt = zip("mimetype", "application/vnd.oasis.opendocument.text", "content.xml", "<x/>");
    byte[] ods =
        zip("mimetype", "application/vnd.oasis.opendocument.spreadsheet", "content.xml", "<x/>");
    byte[] odp =
        zip("mimetype", "application/vnd.oasis.opendocument.presentation", "content.xml", "<x/>");
    byte[] archive = zip("hop-dong/a.pdf", "%PDF-1.7", "hop-dong/b.txt", "ghi chu");

    assertThat(validator.validate("slide.pptx", pptx).contentType())
        .isEqualTo("application/vnd.openxmlformats-officedocument.presentationml.presentation");
    assertThat(validator.validate("van-ban.odt", odt).contentType())
        .isEqualTo("application/vnd.oasis.opendocument.text");
    assertThat(validator.validate("bang.ods", ods).contentType())
        .isEqualTo("application/vnd.oasis.opendocument.spreadsheet");
    assertThat(validator.validate("trinh-chieu.odp", odp).contentType())
        .isEqualTo("application/vnd.oasis.opendocument.presentation");
    assertThat(validator.validate("ho-so.zip", archive).contentType()).isEqualTo("application/zip");
  }

  @Test
  void acceptsPlainTextAndCsvInAnyEightBitEncoding() {
    byte[] utf8 = "Họ tên,Ngày\r\nNguyễn Văn A,01/01/2026\r\n".getBytes(StandardCharsets.UTF_8);
    byte[] latin = {'T', 'e', 'n', (byte) 0xE9, '\t', 'a', '\n'};

    assertThat(validator.validate("ds.csv", utf8).contentType()).isEqualTo("text/csv");
    assertThat(validator.validate("ghi-chu.txt", latin).contentType()).isEqualTo("text/plain");
  }

  @Test
  void rejectsDisguisedOrBinaryText() throws IOException {
    byte[] exe = {'M', 'Z', 0x00, 0x01, 0x02, 0x03, 0x04, 0x05};

    assertUnsupported("anh.jpg", exe);
    assertUnsupported("ghi-chu.txt", new byte[] {'a', 'b', 0x00, 'c'});
    assertUnsupported("chay.exe", withPadding(hex("d0cf11e0a1b11ae1")));
    assertUnsupported("hop-dong.docx", zip("readme.txt", "hello", "data.bin", "x"));
    assertUnsupported("ghi-chu.txt", withPadding(hex("424d36000000")));
    assertThatThrownBy(() -> validator.validate("fake.pdf", exe))
        .isInstanceOf(BusinessException.class)
        .hasMessageContaining("HEIC")
        .hasMessageContaining("ZIP")
        .hasMessageContaining("CSV");
  }

  @Test
  void rejectsEmptyFile() {
    assertThatThrownBy(() -> validator.validate("empty.pdf", new byte[0]))
        .isInstanceOf(BusinessException.class)
        .extracting(ex -> ((BusinessException) ex).getErrorCode())
        .isEqualTo(DocumentErrorCode.DOC_EMPTY_FILE);
  }

  @ParameterizedTest(name = "{0} previewable={1}")
  @CsvSource({
    "application/pdf, true",
    "image/jpeg, true",
    "image/png, true",
    "image/webp, true",
    "image/gif, true",
    "image/heic, false",
    "image/tiff, false",
    "application/zip, false",
    "text/plain, false",
    "application/vnd.openxmlformats-officedocument.presentationml.presentation, false"
  })
  void previewsWebpAndGifOnly(String mime, boolean previewable) {
    assertThat(FileValidator.isPreviewable(mime)).isEqualTo(previewable);
    LibraryDocumentVersion version =
        new LibraryDocumentVersion(null, null, null, 1, "b", "k", "f", mime, 1L, null, null);
    assertThat(version.isPreviewable()).isEqualTo(previewable);
  }

  @Test
  void readsOnlyTheHeadOfLargeNonZipFile() {
    CountingSource source = new CountingSource(LIMIT);

    assertThatCode(() -> validator.validate("lon.pdf", source)).doesNotThrowAnyException();
    assertThat(source.bytesRead).isLessThanOrEqualTo(64 * 1024);
  }

  private void assertUnsupported(String name, byte[] bytes) {
    assertThatThrownBy(() -> validator.validate(name, bytes))
        .as(name)
        .isInstanceOf(BusinessException.class)
        .extracting(ex -> ((BusinessException) ex).getErrorCode())
        .isEqualTo(DocumentErrorCode.DOC_UNSUPPORTED_TYPE);
  }

  /** A source that reports {@code size} bytes but only serves {@code head}. */
  private static UploadSource sized(byte[] head, long size) {
    return new UploadSource() {
      @Override
      public long size() {
        return size;
      }

      @Override
      public InputStream open() {
        return new ByteArrayInputStream(head);
      }
    };
  }

  /** A PDF source of {@code size} bytes that counts how many bytes the validator reads. */
  private static final class CountingSource implements UploadSource {
    private final long size;
    private long bytesRead;

    CountingSource(long size) {
      this.size = size;
    }

    @Override
    public long size() {
      return size;
    }

    @Override
    public InputStream open() {
      byte[] header = "%PDF-1.7\n".getBytes(StandardCharsets.US_ASCII);
      return new InputStream() {
        private long pos;

        @Override
        public int read() {
          if (pos >= size) {
            return -1;
          }
          bytesRead++;
          return pos < header.length ? header[(int) pos++] : (int) (pos++ & 0x3F);
        }
      };
    }
  }

  private static byte[] zip(String... nameContentPairs) throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    try (ZipOutputStream zip = new ZipOutputStream(out)) {
      for (int i = 0; i < nameContentPairs.length; i += 2) {
        zip.putNextEntry(new ZipEntry(nameContentPairs[i]));
        zip.write(nameContentPairs[i + 1].getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
      }
    }
    return out.toByteArray();
  }

  private static byte[] hex(String hex) {
    byte[] out = new byte[hex.length() / 2];
    for (int i = 0; i < out.length; i++) {
      out[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
    }
    return out;
  }

  private static byte[] withPadding(byte[] header) {
    byte[] out = new byte[header.length + 32];
    System.arraycopy(header, 0, out, 0, header.length);
    return out;
  }
}
