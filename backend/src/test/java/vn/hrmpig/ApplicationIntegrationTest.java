package vn.hrmpig;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import vn.hrmpig.support.IntegrationTestSupport;

/** Starts the whole application against real PostgreSQL 16 and Redis 7 (TC-08). */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ApplicationIntegrationTest extends IntegrationTestSupport {

  @LocalServerPort private int port;
  @Autowired private Environment environment;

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

  @Test
  void enablesHibernateBatchingAndHotQueryIndexes() {
    assertThat(environment.getProperty("spring.jpa.properties.hibernate.jdbc.batch_size"))
        .isEqualTo("50");
    assertThat(environment.getProperty("spring.jpa.properties.hibernate.jdbc.batch_versioned_data"))
        .isEqualTo("true");
    assertThat(environment.getProperty("spring.jpa.properties.hibernate.order_inserts"))
        .isEqualTo("true");
    assertThat(environment.getProperty("spring.jpa.properties.hibernate.order_updates"))
        .isEqualTo("true");

    JdbcTemplate owner =
        new JdbcTemplate(
            new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
    Integer applied =
        owner.queryForObject(
            "select count(*) from flyway_schema_history where script = ? and success",
            Integer.class,
            "V202612171200__perf_hot_query_indexes.sql");
    assertThat(applied).isEqualTo(1);

    List<String> indexes =
        owner.queryForList(
            "select indexname from pg_indexes where schemaname = 'public'"
                + " and indexname in ("
                + "'ix_att_punch_company_work_date',"
                + "'ix_wf_request_company_status_from',"
                + "'ix_wf_request_step_pending_reminder',"
                + "'ix_ntf_notification_announcement_recipient')",
            String.class);
    assertThat(indexes)
        .containsExactlyInAnyOrder(
            "ix_att_punch_company_work_date",
            "ix_wf_request_company_status_from",
            "ix_wf_request_step_pending_reminder",
            "ix_ntf_notification_announcement_recipient");
  }
}
