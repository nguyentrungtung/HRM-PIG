package vn.hrmpig.workflow.internal.service;

import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import vn.hrmpig.organization.CompanyCreated;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.tenant.CurrentTenant;
import vn.hrmpig.shared.tenant.TenantContext;
import vn.hrmpig.workflow.internal.entity.RequestField;
import vn.hrmpig.workflow.internal.entity.RequestType;
import vn.hrmpig.workflow.internal.entity.RequestTypeStatus;
import vn.hrmpig.workflow.internal.entity.RequestTypeTemplate;
import vn.hrmpig.workflow.internal.repository.RequestTypeRepository;

/**
 * Every company has the BR-09 template types (AC1): created with the company, and added on start to
 * companies that existed before the workflow module did.
 */
@Service
public class RequestTypeTemplateService implements ApplicationRunner {

  private static final Logger LOG = LoggerFactory.getLogger(RequestTypeTemplateService.class);

  private final RequestTypeRepository types;
  private final OrganizationFacade organization;
  private final CurrentTenant currentTenant;
  private final TransactionTemplate transaction;

  /** Wires the repository, the organization module and transactions. */
  public RequestTypeTemplateService(
      RequestTypeRepository types,
      OrganizationFacade organization,
      CurrentTenant currentTenant,
      TransactionTemplate transaction) {
    this.types = types;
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
    int added = 0;
    for (RequestTypeTemplate template : RequestTypeTemplate.values()) {
      if (!types.existsByCompanyIdAndTemplateCode(companyId, template)) {
        types.save(fromTemplate(groupId, companyId, template));
        added++;
      }
    }
    if (added > 0) {
      LOG.info("Template request types created companyId={} count={}", companyId, added);
    }
  }

  private static RequestType fromTemplate(
      UUID groupId, UUID companyId, RequestTypeTemplate template) {
    RequestType type = new RequestType(groupId, companyId, template, RequestTypeStatus.ACTIVE);
    type.define(
        template.displayName(),
        null,
        template.fields().stream()
            .map(spec ->
                new RequestField(
                    UUID.randomUUID(),
                    spec.label(),
                    spec.type(),
                    spec.required(),
                    spec.options(),
                    spec.systemKey()))
            .toList(),
        template.steps());
    return type;
  }
}
