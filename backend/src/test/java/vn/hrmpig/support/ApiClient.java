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

  /** A fresh "browser" talking to {@code localhost:port}. */
  public ApiClient(int port) {
    this.port = port;
    this.http = HttpClient.newBuilder().cookieHandler(cookies).build();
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

  /** POST a JSON body. */
  public HttpResponse<String> post(String path, String json) {
    return send("POST", path, json);
  }

  /** PUT a JSON body. */
  public HttpResponse<String> put(String path, String json) {
    return send("PUT", path, json);
  }

  /** DELETE. */
  public HttpResponse<String> delete(String path) {
    return send("DELETE", path, null);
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
