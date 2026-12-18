package vn.hrmpig.identity.internal.service;

import java.time.Clock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;
import vn.hrmpig.identity.Feature;
import vn.hrmpig.identity.IdentityPermissions;
import vn.hrmpig.identity.internal.entity.Account;
import vn.hrmpig.identity.internal.entity.Role;
import vn.hrmpig.identity.internal.entity.RoleAssignment;
import vn.hrmpig.identity.internal.entity.RolePermission;
import vn.hrmpig.identity.internal.entity.RoleScope;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.identity.internal.repository.RoleAssignmentRepository;
import vn.hrmpig.identity.internal.repository.RoleRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.organization.UnitTreeChanged;
import vn.hrmpig.shared.cache.CacheNames;
import vn.hrmpig.shared.tenant.CurrentTenant;
import vn.hrmpig.shared.tenant.TenantContext;

/**
 * Computes {@link AccountAccess} from the account's assignments. Read with a group-wide context: an
 * account's roles may sit in companies the request has not resolved yet.
 */
@Service
public class AccessService {

  private final AccountRepository accounts;
  private final RoleAssignmentRepository assignments;
  private final RoleRepository roles;
  private final OrganizationFacade organization;
  private final CurrentTenant currentTenant;
  private final TransactionTemplate transaction;
  private final Clock clock;

  /** Wires repositories, the organization module, the tenant context and transactions. */
  @SuppressWarnings("PMD.ExcessiveParameterList")
  public AccessService(
      AccountRepository accounts,
      RoleAssignmentRepository assignments,
      RoleRepository roles,
      OrganizationFacade organization,
      CurrentTenant currentTenant,
      TransactionTemplate transaction,
      Clock clock) {
    this.clock = clock;
    this.accounts = accounts;
    this.assignments = assignments;
    this.roles = roles;
    this.organization = organization;
    this.currentTenant = currentTenant;
    // own transaction (and connection): the group-wide tenant context applies at connection
    // checkout,
    // so it must not join the caller's transaction, which sees fewer companies
    this.transaction = new TransactionTemplate(transaction.getTransactionManager());
    this.transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    this.transaction.setReadOnly(true);
  }

  /** Current access of an account (cached until the next {@link AccessChanged}). */
  @Cacheable(cacheNames = CacheNames.ROLE_PERMISSIONS, key = "#accountId")
  public AccountAccess load(UUID accountId) {
    UUID groupId = organization.groupId();
    return currentTenant.callAs(
        TenantContext.wholeGroup(groupId), () -> transaction.execute(status -> compute(accountId)));
  }

  /** Any role, assignment or status changed: recompute everybody on their next request. */
  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
  @CacheEvict(cacheNames = CacheNames.ROLE_PERMISSIONS, allEntries = true)
  public void onAccessChanged(AccessChanged event) {
    // the annotation does the work
  }

  /** A unit was added, moved or deleted: unit scopes reach other units now. */
  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
  @CacheEvict(cacheNames = CacheNames.ROLE_PERMISSIONS, allEntries = true)
  public void onUnitTreeChanged(UnitTreeChanged event) {
    // the annotation does the work
  }

  /** Clears stale Redis role-permission entries on startup (e.g., after SQL migrations). */
  @EventListener(ApplicationReadyEvent.class)
  @CacheEvict(cacheNames = CacheNames.ROLE_PERMISSIONS, allEntries = true)
  public void onApplicationReady() {
    // the annotation does the work
  }

  /**
   * Whether the account may still use the system, read without the cache on every request: a lock
   * takes effect at once even when a stale access is cached (AC5).
   */
  public boolean isActive(UUID accountId) {
    return accounts.findById(accountId).map(a -> a.isActiveOn(Dates.today(clock))).orElse(false);
  }

  private AccountAccess compute(UUID accountId) {
    Account account = accounts.findById(accountId).orElse(null);
    if (account == null) {
      return AccountAccess.inactive(accountId);
    }
    List<RoleAssignment> held = assignments.findByAccountId(accountId);
    Map<UUID, Role> byId =
        roles.findAllById(held.stream().map(RoleAssignment::getRoleId).toList()).stream()
            .collect(Collectors.toMap(Role::getId, Function.identity()));
    Map<UUID, Set<String>> perCompany = new HashMap<>();
    Set<String> groupAuthorities = new HashSet<>();
    List<DataScopes.Grant> grants = new ArrayList<>();
    for (RoleAssignment assignment : held) {
      Role role = byId.get(assignment.getRoleId());
      if (role == null) {
        continue;
      }
      Set<String> inCompany = perCompany.computeIfAbsent(role.getCompanyId(), c -> new HashSet<>());
      addRolePermissions(role, account.isSystemAdmin(), inCompany);
      if (role.getScope() == RoleScope.GROUP) {
        addRolePermissions(role, account.isSystemAdmin(), groupAuthorities);
      }
      Set<UUID> units =
          role.getScope() == RoleScope.UNIT && assignment.getUnitId() != null
              ? organization.unitSubtree(assignment.getUnitId())
              : Set.of();
      grants.add(new DataScopes.Grant(role.getCompanyId(), role.getScope(), units));
    }
    Set<String> authorities = new HashSet<>();
    perCompany.values().forEach(authorities::addAll);
    return new AccountAccess(
        accountId,
        account.isActiveOn(Dates.today(clock)),
        account.isSystemAdmin(),
        authorities,
        perCompany,
        groupAuthorities,
        DataScopes.union(grants));
  }

  private static void addRolePermissions(Role role, boolean systemAdmin, Set<String> target) {
    role.getPermissions().stream()
        .filter(p -> !systemAdmin || p.feature() != Feature.PRIVACY)
        .map(RolePermission::authority)
        .forEach(target::add);
    if (role.isViewSensitive()) {
      target.add(IdentityPermissions.SENSITIVE_VIEW);
    }
  }
}
