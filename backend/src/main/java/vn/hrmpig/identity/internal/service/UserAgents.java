package vn.hrmpig.identity.internal.service;

/**
 * Names the browser and operating system of a {@code User-Agent} header for people to read (BR-40).
 * A few ordered rules, no library: good enough to recognise one's own devices, not a fingerprint.
 */
final class UserAgents {

  /** Browser and operating system, "Khác" when unknown. */
  record Described(String browser, String os) {}

  private static final String UNKNOWN = "Khác";

  private UserAgents() {}

  static Described describe(String userAgent) {
    String ua = userAgent == null ? "" : userAgent;
    return new Described(browser(ua), os(ua));
  }

  private static String browser(String ua) {
    if (ua.contains("Edg/")) {
      return "Edge";
    }
    if (ua.contains("OPR/") || ua.contains("Opera")) {
      return "Opera";
    }
    if (ua.contains("Firefox/") || ua.contains("FxiOS/")) {
      return "Firefox";
    }
    if (ua.contains("Chrome/") || ua.contains("CriOS/")) {
      return "Chrome";
    }
    if (ua.contains("Safari/")) {
      return "Safari";
    }
    return UNKNOWN;
  }

  private static String os(String ua) {
    if (ua.contains("Windows")) {
      return "Windows";
    }
    if (ua.contains("iPhone") || ua.contains("iPad")) {
      return "iOS";
    }
    if (ua.contains("Android")) {
      return "Android";
    }
    if (ua.contains("Mac OS X") || ua.contains("Macintosh")) {
      return "macOS";
    }
    if (ua.contains("Linux")) {
      return "Linux";
    }
    return UNKNOWN;
  }
}
