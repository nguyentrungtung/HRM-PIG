package vn.hrmpig.identity.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;
import vn.hrmpig.identity.DataScope;
import vn.hrmpig.identity.internal.entity.Account;
import vn.hrmpig.identity.internal.entity.AccountStatus;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.devseed.DevSeedContext;
import vn.hrmpig.shared.devseed.DevSeedStep;
import vn.hrmpig.shared.tenant.CurrentTenant;

/** Gates and safety of the demo data runner (TASK-050 AC3, AC6, AC7). */
class DevSeedRunnerTest {

  private final AccountRepository accounts = mock(AccountRepository.class);
  private final AccessService access = mock(AccessService.class);
  private final OrganizationFacade organization = mock(OrganizationFacade.class);
  private final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
  private final UUID groupId = UUID.randomUUID();
  private final List<String> calls = new ArrayList<>();

  @BeforeEach
  void groupAndAdmin() {
    when(organization.groupId()).thenReturn(groupId);
    Account admin = new Account("admin@hrm.local", "hash", AccountStatus.ACTIVE);
    admin.grantSystemAdmin();
    when(accounts.findFirstBySystemAdminTrueAndStatusOrderByCreatedAtAsc(AccountStatus.ACTIVE))
        .thenReturn(Optional.of(admin));
    when(access.load(any()))
        .thenReturn(new AccountAccess(null, true, true, Set.of(), Map.of(), DataScope.none()));
  }

  @Test
  void runsEveryStepInOrderAsTheSystemAdministrator() {
    when(organization.companyIds()).thenReturn(List.of());

    runner(step(30, "employee"), step(10, "organization"), step(20, "identity")).run(null);

    assertThat(calls).containsExactly("organization", "identity", "employee");
    assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
  }

  @Test
  void skipsWhenCompaniesExist() {
    when(organization.companyIds()).thenReturn(List.of(UUID.randomUUID()));

    runner(step(10, "organization")).run(null);

    assertThat(calls).isEmpty();
  }

  @Test
  void skipsWithoutSystemAdmin() {
    when(organization.companyIds()).thenReturn(List.of());
    when(accounts.findFirstBySystemAdminTrueAndStatusOrderByCreatedAtAsc(AccountStatus.ACTIVE))
        .thenReturn(Optional.empty());

    runner(step(10, "organization")).run(null);

    assertThat(calls).isEmpty();
    verify(access, never()).load(any());
  }

  @Test
  void failingStepIsLoggedAndDoesNotStopStartup() {
    when(organization.companyIds()).thenReturn(List.of());
    DevSeedStep failing =
        new DevSeedStep() {
          @Override
          public int order() {
            return 20;
          }

          @Override
          public void seed(DevSeedContext context) {
            throw new IllegalStateException("boom");
          }
        };

    boolean seeded = runner(step(10, "organization"), failing, step(30, "employee")).seed();

    assertThat(seeded).isFalse();
    assertThat(calls).containsExactly("organization");
    verify(transactions).rollback(any());
    assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
  }

  @Test
  void unreadableCompaniesAreLoggedAndDoNotStopStartup() {
    when(organization.companyIds()).thenThrow(new IllegalStateException("database down"));

    runner(step(10, "organization")).run(null);

    assertThat(calls).isEmpty();
  }

  @Test
  void unreadableAccessIsLoggedAndDoesNotStopStartup() {
    when(access.load(any())).thenThrow(new IllegalStateException("redis down"));

    boolean seeded = runner(step(10, "organization")).seed();

    assertThat(seeded).isFalse();
    assertThat(calls).isEmpty();
    assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
  }

  private DevSeedRunner runner(DevSeedStep... steps) {
    return new DevSeedRunner(
        accounts, access, organization, new CurrentTenant(List.of()), transactions, List.of(steps));
  }

  private DevSeedStep step(int order, String name) {
    return new DevSeedStep() {
      @Override
      public int order() {
        return order;
      }

      @Override
      public void seed(DevSeedContext context) {
        List<String> held =
            SecurityContextHolder.getContext().getAuthentication().getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .toList();
        assertThat(held).contains("ROLE_SYSTEM_ADMIN");
        calls.add(name);
      }
    };
  }
}
