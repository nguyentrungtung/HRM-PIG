package vn.hrmpig.identity.internal.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import vn.hrmpig.identity.internal.entity.Account;
import vn.hrmpig.identity.internal.entity.AccountStatus;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.devseed.DevSeedContext;
import vn.hrmpig.shared.devseed.DevSeedOnly;
import vn.hrmpig.shared.devseed.DevSeedStep;
import vn.hrmpig.shared.tenant.CurrentTenant;
import vn.hrmpig.shared.tenant.TenantContext;

/**
 * Fills an empty dev database with demo data (TASK-050) when {@code APP_SEED_DEMO=true} in a dev
 * runtime ({@link DevSeedOnly}): runs every module's {@link DevSeedStep} as the oldest active
 * system administrator, so the services check permissions, encrypt and audit as usual. One new
 * transaction: a failing step leaves nothing behind, and any failure is logged without stopping
 * startup. Lives in identity because only identity can act as an account.
 */
@Component
@DevSeedOnly
@Order(Ordered.LOWEST_PRECEDENCE) // after the first administrator (AdminSeeder) and template roles
public class DevSeedRunner implements ApplicationRunner {

  private static final Logger LOG = LoggerFactory.getLogger(DevSeedRunner.class);
  private static final String SYSTEM_ADMIN = "ROLE_SYSTEM_ADMIN";

  private final AccountRepository accounts;
  private final AccessService access;
  private final OrganizationFacade organization;
  private final CurrentTenant currentTenant;
  private final TransactionTemplate transaction;
  private final List<DevSeedStep> steps;

  /** Wires the account lookup, the access of the administrator, tenancy and every seed step. */
  public DevSeedRunner(
      AccountRepository accounts,
      AccessService access,
      OrganizationFacade organization,
      CurrentTenant currentTenant,
      PlatformTransactionManager transactionManager,
      List<DevSeedStep> steps) {
    this.accounts = accounts;
    this.access = access;
    this.organization = organization;
    this.currentTenant = currentTenant;
    // own transaction: the group-wide tenant context applies when the connection is taken, and a
    // failure must not mark a caller's transaction rollback-only
    this.transaction = new TransactionTemplate(transactionManager);
    this.transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    this.steps = List.copyOf(steps);
  }

  /** Seeds only a database without companies (AC3): restarts never add a second copy. */
  @Override
  public void run(ApplicationArguments args) {
    boolean empty;
    try {
      empty =
          currentTenant.callAs(
              TenantContext.wholeGroup(organization.groupId()),
              () -> organization.companyIds().isEmpty());
    } catch (RuntimeException e) { // dev convenience only: the application still starts
      LOG.error("Demo data skipped: could not read the companies", e);
      return;
    }
    if (!empty) {
      LOG.info("Demo data skipped: the database already has companies");
      return;
    }
    seed();
  }

  /**
   * Runs every seed step, without looking at existing data.
   *
   * @return true when the demo data was stored; false when skipped or rolled back
   */
  boolean seed() {
    return seed(steps);
  }

  boolean seed(List<DevSeedStep> chosen) {
    Optional<Account> admin =
        accounts.findFirstBySystemAdminTrueAndStatusOrderByCreatedAtAsc(AccountStatus.ACTIVE);
    if (admin.isEmpty()) {
      LOG.warn(
          "Demo data skipped: no active system administrator (set ADMIN_EMAIL and"
              + " ADMIN_INITIAL_PASSWORD)");
      return false;
    }
    SecurityContext previous = SecurityContextHolder.getContext();
    try {
      UUID groupId = organization.groupId();
      SecurityContextHolder.setContext(actingAs(admin.get(), groupId));
      currentTenant.runAs(
          TenantContext.wholeGroup(groupId),
          () -> transaction.executeWithoutResult(status -> runSteps(chosen)));
      LOG.info("Demo data seeded ({} steps)", chosen.size());
      return true;
    } catch (RuntimeException e) { // dev convenience only: an empty database still starts
      LOG.error("Demo data seeding failed, nothing was stored", e);
      return false;
    } finally {
      SecurityContextHolder.setContext(previous);
    }
  }

  private static void runSteps(List<DevSeedStep> chosen) {
    DevSeedContext context = new DevSeedContext();
    chosen.stream()
        .sorted(Comparator.comparingInt(DevSeedStep::order))
        .forEach(step -> step.seed(context));
  }

  /** The authentication a request of this (active) administrator gets (AccountAccessRefresher). */
  private SecurityContext actingAs(Account admin, UUID groupId) {
    AccountAccess current = access.load(admin.getId());
    List<GrantedAuthority> granted = new ArrayList<>();
    granted.add(new SimpleGrantedAuthority(SYSTEM_ADMIN));
    current.authorities().forEach(a -> granted.add(new SimpleGrantedAuthority(a)));
    UsernamePasswordAuthenticationToken authentication =
        UsernamePasswordAuthenticationToken.authenticated(
            new AuthenticatedAccount(admin.getId(), admin.getEmail(), groupId, true),
            null,
            granted);
    authentication.setDetails(current);
    SecurityContext context = SecurityContextHolder.createEmptyContext();
    context.setAuthentication(authentication);
    return context;
  }
}
