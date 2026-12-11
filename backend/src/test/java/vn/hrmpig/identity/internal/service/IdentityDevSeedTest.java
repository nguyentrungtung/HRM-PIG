package vn.hrmpig.identity.internal.service;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.crypto.password.PasswordEncoder;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.identity.internal.repository.RoleRepository;
import vn.hrmpig.shared.devseed.DevSeedContext;

/** Demo accounts need a usable APP_SEED_PASSWORD (TASK-050 AC5, BR-39 length 10–128). */
class IdentityDevSeedTest {

  private final AccountRepository accounts = mock(AccountRepository.class);
  private final RoleRepository roles = mock(RoleRepository.class);
  private final RoleAssigner assigner = mock(RoleAssigner.class);
  private final PasswordEncoder encoder = mock(PasswordEncoder.class);

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {"   ", "123456789"})
  void noAccountsWithoutUsablePassword(String password) {
    seed(password);
  }

  @Test
  void noAccountsWithTooLongPassword() {
    seed("x".repeat(129));
  }

  private void seed(String password) {
    IdentityDevSeed step =
        new IdentityDevSeed(
            accounts, roles, assigner, encoder, new DevSeedProperties(true, password));

    step.seed(new DevSeedContext());

    verifyNoInteractions(accounts, roles, assigner, encoder);
  }
}
