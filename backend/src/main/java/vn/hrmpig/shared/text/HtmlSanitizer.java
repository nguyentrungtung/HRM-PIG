package vn.hrmpig.shared.text;

import java.util.Arrays;
import java.util.stream.Collectors;
import org.owasp.html.HtmlPolicyBuilder;
import org.owasp.html.PolicyFactory;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;

/**
 * Cleans the HTML of formatted text fields (TASK-062 AC6) with a whitelist: paragraphs, line
 * breaks, bold, italic, underline, strike, lists and http(s)/mailto links — the formatting the web
 * editor offers. Anything else (scripts, styles, event handlers, other tags) is dropped. Plain text
 * (no leading tag) is escaped and kept line by line as paragraphs, so every stored value is HTML.
 */
public final class HtmlSanitizer {

  /** Most characters of stored HTML (the columns of formatted text fields). */
  public static final int MAX_LENGTH = 5000;

  private static final PolicyFactory POLICY =
      new HtmlPolicyBuilder()
          .allowElements("p", "br", "strong", "em", "u", "s", "ul", "ol", "li", "a")
          .allowUrlProtocols("http", "https", "mailto")
          .allowAttributes("href")
          .onElements("a")
          .requireRelsOnLinks("noopener", "noreferrer", "nofollow")
          .toFactory();

  private HtmlSanitizer() {}

  /**
   * The safe HTML of a formatted text value.
   *
   * @param input HTML from the editor, or plain text; may be {@code null}
   * @return the cleaned HTML, or {@code null} when nothing visible is left
   * @throws BusinessException VALIDATION_FAILED when the cleaned HTML is longer than {@link
   *     #MAX_LENGTH}
   */
  public static String clean(String input) {
    if (input == null || input.isBlank()) {
      return null;
    }
    String html = input.stripLeading().startsWith("<") ? input : paragraphs(input);
    String cleaned = POLICY.sanitize(html);
    if (!hasText(cleaned)) {
      return null;
    }
    if (cleaned.length() > MAX_LENGTH) {
      throw new BusinessException(
          CommonErrorCode.VALIDATION_FAILED,
          "Formatted text is longer than " + MAX_LENGTH + " characters");
    }
    return cleaned;
  }

  private static String paragraphs(String text) {
    return Arrays.stream(text.split("\n", -1))
        .map(line -> "<p>" + escape(line.stripTrailing()) + "</p>")
        .collect(Collectors.joining());
  }

  private static String escape(String text) {
    return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
  }

  private static boolean hasText(String html) {
    return !html.replaceAll("<[^>]*>", "").isBlank();
  }
}
