package vn.hrmpig.identity.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import vn.hrmpig.identity.internal.entity.Account;
import vn.hrmpig.identity.internal.repository.AccountRepository;

/** TC-10 (TASK-049): the seeder alone creates one system administrator, once. */
class AdminSeederTest {

  private static final String PASSWORD = "initial-admin-password"; // test-only, kit:allow-secret

  @Test
  void seedsOneSystemAdminOnce() {
    List<Account> stored = new ArrayList<>();
    AccountRepository repository = mock(AccountRepository.class);
    when(repository.count()).thenAnswer(i -> (long) stored.size());
    when(repository.save(any(Account.class)))
        .thenAnswer(i -> {
          stored.add(i.getArgument(0));
          return i.getArgument(0);
        });
    var encoder =
        new DelegatingPasswordEncoder(
            "argon2", Map.of("argon2", new Argon2PasswordEncoder(16, 32, 1, 1024, 1)));
    var seeder =
        new AdminSeeder(
            repository, encoder, new AdminSeeder.AdminProperties(" admin@example.com ", PASSWORD));

    seeder.run(null);
    seeder.run(null);

    assertThat(stored)
        .singleElement()
        .satisfies(a -> {
          assertThat(a.getEmail()).isEqualTo("admin@example.com");
          assertThat(a.isSystemAdmin()).isTrue();
          assertThat(a.getPasswordHash()).startsWith("{argon2}$argon2id$");
          assertThat(encoder.matches(PASSWORD, a.getPasswordHash())).isTrue();
        });
  }
}
