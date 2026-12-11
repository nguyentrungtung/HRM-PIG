package vn.hrmpig.identity.internal.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.identity.internal.entity.Account;
import vn.hrmpig.identity.internal.entity.AccountStatus;
import vn.hrmpig.identity.internal.repository.AccountRepository;

/**
 * Creates the first administrator from {@code ADMIN_EMAIL} + {@code ADMIN_INITIAL_PASSWORD} when no
 * account exists yet (AC7, Q1). No default password ships in the code.
 */
@Component
@EnableConfigurationProperties(AdminSeeder.AdminProperties.class)
@Order(Ordered.HIGHEST_PRECEDENCE + 20) // before DevSeedRunner, which acts as this account
public class AdminSeeder implements ApplicationRunner {

  private static final Logger LOG = LoggerFactory.getLogger(AdminSeeder.class);
  private static final int MIN_PASSWORD = 10;
  private static final int MAX_PASSWORD = 128;

  private final AccountRepository accounts;
  private final PasswordEncoder passwordEncoder;
  private final AdminProperties admin;

  /** Wires the repository, the password encoder and the admin settings. */
  public AdminSeeder(
      AccountRepository accounts, PasswordEncoder passwordEncoder, AdminProperties admin) {
    this.accounts = accounts;
    this.passwordEncoder = passwordEncoder;
    this.admin = admin;
  }

  @Override
  @Transactional
  public void run(ApplicationArguments args) {
    if (accounts.count() > 0) {
      return;
    }
    if (isBlank(admin.email()) || isBlank(admin.initialPassword())) {
      LOG.warn("No account exists and ADMIN_EMAIL / ADMIN_INITIAL_PASSWORD are not set");
      return;
    }
    int length = admin.initialPassword().length();
    if (length < MIN_PASSWORD || length > MAX_PASSWORD) {
      throw new IllegalStateException("ADMIN_INITIAL_PASSWORD must be 10–128 characters (BR-39)");
    }
    Account account =
        new Account(
            admin.email().strip(),
            passwordEncoder.encode(admin.initialPassword()),
            AccountStatus.ACTIVE);
    account.grantSystemAdmin();
    accounts.save(account);
    LOG.info("Initial administrator account created");
  }

  private static boolean isBlank(String value) {
    return value == null || value.isBlank();
  }

  /**
   * First administrator, read from the environment.
   *
   * @param email login e-mail
   * @param initialPassword first password (BR-39 length)
   */
  @ConfigurationProperties("app.identity.admin")
  public record AdminProperties(String email, String initialPassword) {}
}
