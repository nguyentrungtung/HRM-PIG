package vn.hrmpig.shared.text;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** TASK-062 AC6: formatted text keeps the allowed formatting and loses anything that can run. */
class HtmlSanitizerTest {

  @Test
  void keepsAllowedFormatting() {
    String html =
        "<p><strong>a</strong> <em>b</em> <u>c</u>"
            + " <s>d</s></p><ul><li>e</li></ul><ol><li>f</li></ol>";
    assertThat(HtmlSanitizer.clean(html)).isEqualTo(html);
  }

  @Test
  void dropsScriptsAndEventHandlers() {
    String cleaned =
        HtmlSanitizer.clean(
            "<p onclick=\"x()\">ok<img src=x onerror=alert(1)></p><script>alert(2)</script>");
    assertThat(cleaned).isEqualTo("<p>ok</p>");
  }

  @Test
  void keepsOnlySafeLinksAndMakesThemOpenSafely() {
    String cleaned =
        HtmlSanitizer.clean(
            "<p><a href=\"javascript:alert(1)\">bad</a> <a href=\"https://x.vn\">ok</a></p>");
    assertThat(cleaned).doesNotContain("javascript");
    assertThat(cleaned).contains("href=\"https://x.vn\"");
    assertThat(cleaned).contains("rel=\"noopener noreferrer nofollow\"");
  }

  @Test
  void emptyFormattingBecomesNothing() {
    assertThat(HtmlSanitizer.clean(null)).isNull();
    assertThat(HtmlSanitizer.clean("  ")).isNull();
    assertThat(HtmlSanitizer.clean("<p></p>")).isNull();
    assertThat(HtmlSanitizer.clean("<script>x</script>")).isNull();
  }

  @Test
  void plainTextBecomesEscapedParagraphs() {
    assertThat(HtmlSanitizer.clean("Ghi chú cũ & <b>\ndòng 2"))
        .isEqualTo("<p>Ghi chú cũ &amp; &lt;b&gt;</p><p>dòng 2</p>");
  }

  @Test
  void keepsVietnameseText() {
    assertThat(HtmlSanitizer.clean("<p>Hợp đồng lao động</p>"))
        .isEqualTo("<p>Hợp đồng lao động</p>");
  }
}
