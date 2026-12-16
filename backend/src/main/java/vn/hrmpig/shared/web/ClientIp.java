package vn.hrmpig.shared.web;

/**
 * Thread-bound client IP address captured from the HTTP request (SEC-15). Empty outside HTTP
 * requests (e.g. background jobs).
 */
public final class ClientIp {

  private static final int MAX_IP_LENGTH = 45;
  private static final ThreadLocal<String> CURRENT = new ThreadLocal<>();

  private ClientIp() {}

  /** Returns the current request's client IP, or {@code null} when not in an HTTP request. */
  public static String current() {
    return CURRENT.get();
  }

  /** Binds {@code ip} for the lifetime of the returned {@link Scope}. */
  public static Scope bind(String ip) {
    String previous = CURRENT.get();
    String normalized = normalize(ip);
    if (normalized == null) {
      CURRENT.remove();
    } else {
      CURRENT.set(normalized);
    }
    return () -> {
      if (previous == null) {
        CURRENT.remove();
      } else {
        CURRENT.set(previous);
      }
    };
  }

  private static String normalize(String ip) {
    if (ip == null) {
      return null;
    }
    String trimmed = ip.trim();
    if (trimmed.isEmpty()) {
      return null;
    }
    return trimmed.length() > MAX_IP_LENGTH ? trimmed.substring(0, MAX_IP_LENGTH) : trimmed;
  }

  /** Restores the previous client IP when closed. */
  public interface Scope extends AutoCloseable {
    @Override
    void close();
  }
}
