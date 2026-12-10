package vn.hrmpig.identity.internal.service;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.internal.dto.AssignmentDto;
import vn.hrmpig.identity.internal.entity.Account;
import vn.hrmpig.identity.internal.entity.AccountStatus;
import vn.hrmpig.identity.internal.entity.Role;
import vn.hrmpig.identity.internal.entity.RoleScope;
import vn.hrmpig.identity.internal.entity.RoleTemplate;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.identity.internal.repository.RoleRepository;
import vn.hrmpig.shared.devseed.DevSeedContext;
import vn.hrmpig.shared.devseed.DevSeedStep;

/**
 * Demo accounts (TASK-050): in every demo company one active account per template role, all with
 * {@code APP_SEED_PASSWORD}, no activation e-mail. Without a usable password no account is made
 * (AC5); the rest of the demo data is still seeded.
 */
@Component
@ConditionalOnProperty(name = "app.seed.demo", havingValue = "true")
@EnableConfigurationProperties(DevSeedProperties.class)
class IdentityDevSeed implements DevSeedStep {

  private static final Logger LOG = LoggerFactory.getLogger(IdentityDevSeed.class);
  private static final int MIN_PASSWORD = 10;
  private static final int MAX_PASSWORD = 128;

  /** Role of each {@link DevSeedContext#ACCOUNT_PREFIXES} entry, same order. */
  private static final List<RoleTemplate> TEMPLATES =
      List.of(RoleTemplate.ADMIN, RoleTemplate.HR, RoleTemplate.MANAGER, RoleTemplate.EMPLOYEE);

  /** Unit the demo manager leads, per demo company (units of OrganizationDevSeed). */
  private static final Map<String, String> MANAGED_UNIT = Map.of("PIG", "HN-KD", "FEED", "BN-SX");

  private final AccountRepository accounts;
  private final RoleRepository roles;
  private final RoleAssigner assigner;
  private final PasswordEncoder passwordEncoder;
  private final DevSeedProperties properties;

  IdentityDevSeed(
      AccountRepository accounts,
      RoleRepository roles,
      RoleAssigner assigner,
      PasswordEncoder passwordEncoder,
      DevSeedProperties properties) {
    this.accounts = accounts;
    this.roles = roles;
    this.assigner = assigner;
    this.passwordEncoder = passwordEncoder;
    this.properties = properties;
  }

  @Override
  public int order() {
    return 20;
  }

  @Override
  public void seed(DevSeedContext context) {
    String password = properties.password();
    if (password == null
        || password.isBlank()
        || password.length() < MIN_PASSWORD
        || password.length() > MAX_PASSWORD) {
      LOG.warn("Demo accounts skipped: APP_SEED_PASSWORD must be 10–128 characters");
      return;
    }
    for (String company : context.companyCodes()) {
      Map<String, UUID> roleIds =
          roles.findByCompanyIdOrderByNameAsc(context.company(company)).stream()
              .collect(Collectors.toMap(Role::getName, Role::getId, (a, b) -> a));
      for (int i = 0; i < TEMPLATES.size(); i++) {
        RoleTemplate template = TEMPLATES.get(i);
        String email = DevSeedContext.accountEmail(DevSeedContext.ACCOUNT_PREFIXES.get(i), company);
        UUID unit =
            template.scope() == RoleScope.UNIT
                ? context.unit(company, MANAGED_UNIT.get(company))
                : null;
        create(email, password, roleOf(roleIds, template, company), unit);
      }
    }
  }

  private void create(String email, String password, UUID roleId, UUID unitId) {
    Account account =
        accounts.saveAndFlush(
            new Account(email, passwordEncoder.encode(password), AccountStatus.ACTIVE));
    assigner.assign(account.getId(), List.of(new AssignmentDto(roleId, unitId)), Action.CREATE);
  }

  private static UUID roleOf(Map<String, UUID> roleIds, RoleTemplate template, String company) {
    return Optional.ofNullable(roleIds.get(template.displayName()))
        .orElseThrow(() ->
            new IllegalStateException(
                "No role " + template.displayName() + " in demo company " + company));
  }
}
