package vn.hrmpig.support;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.document.internal.service.FileStoragePort;
import vn.hrmpig.document.internal.service.VirusScannerPort;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.organization.OrganizationFacade;

/**
 * Shared Spring Boot HTTP test base using the cached context configuration and {@link HrFixture}.
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
public abstract class AbstractApiIntegrationTest extends IntegrationTestSupport {

  @LocalServerPort protected int port;
  @Autowired protected AccountRepository accounts;
  @Autowired protected PasswordEncoder passwordEncoder;
  @Autowired protected JsonMapper json;
  @Autowired protected OrganizationFacade organization;

  @MockitoBean protected JavaMailSender mail;
  @MockitoBean protected VirusScannerPort scanner;
  @MockitoBean protected FileStoragePort storage;

  protected HrFixture fx;
  protected JdbcTemplate owner;

  @BeforeEach
  void initFixture() {
    when(storage.defaultBucket()).thenReturn("test-bucket");
    doNothing().when(mail).send(any(SimpleMailMessage.class));
    owner = HrFixture.owner();
    fx = new HrFixture(port, accounts, passwordEncoder, json, organization);
  }

  @AfterEach
  void closeFixture() {
    if (fx != null) {
      fx.close();
    }
  }

  /** Runs a count query as the table owner (bypassing RLS). */
  protected long queryCount(String sql, Object... args) {
    Long value = owner.queryForObject(sql, Long.class, args);
    return value == null ? 0 : value;
  }
}
