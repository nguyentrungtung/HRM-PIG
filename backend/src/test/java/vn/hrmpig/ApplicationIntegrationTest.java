package vn.hrmpig;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import vn.hrmpig.support.IntegrationTestSupport;

/** Starts the whole application against real PostgreSQL 16 and Redis 7 (TC-08). */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ApplicationIntegrationTest extends IntegrationTestSupport {

  @LocalServerPort private int port;

  @Test
  void startsAndServesHealth() throws Exception {
    JdbcTemplate owner = // the application user may not read the migration history
        new JdbcTemplate(
            new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
    Integer baselines =
        owner.queryForObject(
            "select count(*) from flyway_schema_history where script like ? and success",
            Integer.class,
            "%__shared_baseline.sql");
    assertThat(baselines).isEqualTo(1);

    HttpResponse<String> response;
    try (HttpClient client = HttpClient.newHttpClient()) {
      response =
          client.send(
              HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/health"))
                  .build(),
              HttpResponse.BodyHandlers.ofString());
    }
    assertThat(response.statusCode()).isEqualTo(200);
    assertThat(response.body()).contains("\"status\":\"ok\"");
  }
}
