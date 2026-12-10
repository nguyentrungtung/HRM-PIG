package vn.hrmpig.identity.internal.service;

import java.util.Arrays;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.event.EventListener;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import vn.hrmpig.identity.internal.entity.Role;
import vn.hrmpig.identity.internal.entity.RoleTemplate;
import vn.hrmpig.identity.internal.repository.RoleRepository;
import vn.hrmpig.organization.CompanyCreated;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.tenant.CurrentTenant;
import vn.hrmpig.shared.tenant.TenantContext;

/**
 * Every company has the four template roles (TASK-015 AC9): created with the company, and added on
 * start to companies that existed before roles did.
 */
@Service
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class RoleTemplateService implements ApplicationRunner {

  private static final Logger LOG = LoggerFactory.getLogger(RoleTemplateService.class);

  private final RoleRepository roles;
  private final OrganizationFacade organization;
  private final CurrentTenant currentTenant;
  private final TransactionTemplate transaction;

  /** Wires the repository, the organization module and transactions. */
  public RoleTemplateService(
      RoleRepository roles,
      OrganizationFacade organization,
      CurrentTenant currentTenant,
      TransactionTemplate transaction) {
    this.roles = roles;
    this.organization = organization;
    this.currentTenant = currentTenant;
    this.transaction = transaction;
  }

  /** Same transaction as the company: both exist, or neither. */
  @EventListener
  public void onCompanyCreated(CompanyCreated event) {
    ensureTemplates(event.groupId(), event.companyId());
  }

  @Override
  public void run(ApplicationArguments args) {
    UUID groupId = organization.groupId();
    currentTenant.runAs(
        TenantContext.wholeGroup(groupId),
        () ->
            transaction.executeWithoutResult(
                status -> organization.companyIds().forEach(id -> ensureTemplates(groupId, id))));
  }

  private void ensureTemplates(UUID groupId, UUID companyId) {
    if (roles.existsByCompanyId(companyId)) {
      return;
    }
    roles.saveAll(
        Arrays.stream(RoleTemplate.values())
            .map(template -> Role.fromTemplate(groupId, companyId, template))
            .toList());
    LOG.info("Template roles created for company {}", companyId);
  }
}
