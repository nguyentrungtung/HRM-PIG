package vn.hrmpig.support;

import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

/** A browser-like HTTP client for integration tests: cookies, CSRF header, JSON bodies. */
public final class ApiClient implements AutoCloseable {

  private final int port;
  private final CookieManager cookies = new CookieManager();
  private final HttpClient http;
  private final String userAgent;

  /** A fresh "browser" talking to {@code localhost:port}. */
  public ApiClient(int port) {
    this(port, null);
  }

  /** A fresh "browser" that sends this {@code User-Agent} header ({@code null}: Java's own). */
  public ApiClient(int port, String userAgent) {
    this.port = port;
    this.userAgent = userAgent;
    this.http = HttpClient.newBuilder().cookieHandler(cookies).build();
  }

  /** Value of a cookie this browser holds, or {@code null}. */
  public String cookie(String name) {
    return cookies.getCookieStore().getCookies().stream()
        .filter(c -> c.getName().equals(name))
        .map(HttpCookie::getValue)
        .findFirst()
        .orElse(null);
  }

  /** Fetches the CSRF cookie and logs in; fails unless the login succeeds. */
  public ApiClient login(String email, String password) {
    send("GET", "/api/v1/auth/csrf", null);
    HttpResponse<String> response =
        send(
            "POST",
            "/api/v1/auth/login",
            "{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password));
    if (response.statusCode() != 204) {
      throw new IllegalStateException(
          "login failed: " + response.statusCode() + " " + response.body());
    }
    return this;
  }

  /** GET. */
  public HttpResponse<String> get(String path) {
    return send("GET", path, null);
  }

  /** GET with {@code Accept: text/event-stream}, returning an open streaming body for SSE tests. */
  public HttpResponse<java.io.InputStream> openStream(String path) {
    HttpRequest.Builder request =
        HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
            .header("Accept", "text/event-stream")
            .GET();
    if (userAgent != null) {
      request.header("User-Agent", userAgent);
    }
    try {
      return http.send(request.build(), HttpResponse.BodyHandlers.ofInputStream());
    } catch (java.io.IOException e) {
      throw new java.io.UncheckedIOException(e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(e);
    }
  }

  /** GET a binary body, e.g. a downloaded workbook. */
  public HttpResponse<byte[]> getBytes(String path) {
    HttpRequest request =
        HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET().build();
    try {
      return http.send(request, HttpResponse.BodyHandlers.ofByteArray());
    } catch (java.io.IOException e) {
      throw new java.io.UncheckedIOException(e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(e);
    }
  }

  /** POST a JSON body and read a binary answer, e.g. a generated workbook. */
  public HttpResponse<byte[]> postBytes(String path, String json) {
    HttpRequest.Builder request =
        HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(json));
    cookies.getCookieStore().getCookies().stream()
        .filter(c -> c.getName().equals("XSRF-TOKEN"))
        .map(HttpCookie::getValue)
        .findFirst()
        .ifPresent(token -> request.header("X-XSRF-TOKEN", token));
    try {
      return http.send(request.build(), HttpResponse.BodyHandlers.ofByteArray());
    } catch (java.io.IOException e) {
      throw new java.io.UncheckedIOException(e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(e);
    }
  }

  /** POST a JSON body. */
  public HttpResponse<String> post(String path, String json) {
    return send("POST", path, json);
  }

  /** PUT a JSON body. */
  public HttpResponse<String> put(String path, String json) {
    return send("PUT", path, json);
  }

  /** PATCH a JSON body. */
  public HttpResponse<String> patch(String path, String json) {
    return send("PATCH", path, json);
  }

  /** DELETE. */
  public HttpResponse<String> delete(String path) {
    return send("DELETE", path, null);
  }

  /** POST a single-file multipart/form-data request. */
  public HttpResponse<String> postMultipart(
      String path, String fieldName, String filename, String contentType, byte[] bytes) {
    String boundary = "----hrm-boundary-" + java.util.UUID.randomUUID();
    byte[] head =
        ("--"
                + boundary
                + "\r\nContent-Disposition: form-data; name=\""
                + fieldName
                + "\"; filename=\""
                + filename
                + "\"\r\nContent-Type: "
                + contentType
                + "\r\n\r\n")
            .getBytes(java.nio.charset.StandardCharsets.UTF_8);
    byte[] tail =
        ("\r\n--" + boundary + "--\r\n").getBytes(java.nio.charset.StandardCharsets.UTF_8);
    byte[] body = new byte[head.length + bytes.length + tail.length];
    System.arraycopy(head, 0, body, 0, head.length);
    System.arraycopy(bytes, 0, body, head.length, bytes.length);
    System.arraycopy(tail, 0, body, head.length + bytes.length, tail.length);

    HttpRequest.Builder request =
        HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
            .header("Content-Type", "multipart/form-data; boundary=" + boundary)
            .POST(HttpRequest.BodyPublishers.ofByteArray(body));
    cookies.getCookieStore().getCookies().stream()
        .filter(c -> c.getName().equals("XSRF-TOKEN"))
        .map(HttpCookie::getValue)
        .findFirst()
        .ifPresent(token -> request.header("X-XSRF-TOKEN", token));
    try {
      return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    } catch (java.io.IOException e) {
      throw new java.io.UncheckedIOException(e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(e);
    }
  }

  private HttpResponse<String> send(String method, String path, String json) {
    HttpRequest.Builder request =
        HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
            .method(
                method,
                json == null
                    ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofString(json));
    if (json != null) {
      request.header("Content-Type", "application/json");
    }
    if (userAgent != null) {
      request.header("User-Agent", userAgent);
    }
    cookies.getCookieStore().getCookies().stream()
        .filter(c -> c.getName().equals("XSRF-TOKEN"))
        .map(HttpCookie::getValue)
        .findFirst()
        .ifPresent(token -> request.header("X-XSRF-TOKEN", token));
    try {
      return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    } catch (java.io.IOException e) {
      throw new java.io.UncheckedIOException(e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(e);
    }
  }

  @Override
  public void close() {
    http.close();
  }
}
