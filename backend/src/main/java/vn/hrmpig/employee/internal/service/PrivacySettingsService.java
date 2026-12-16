package vn.hrmpig.employee.internal.service;

import java.util.UUID;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import vn.hrmpig.employee.internal.dto.PrivacySettingsRequest;
import vn.hrmpig.employee.internal.dto.PrivacySettingsResponse;
import vn.hrmpig.employee.internal.entity.PrivacySettings;
import vn.hrmpig.employee.internal.repository.PrivacySettingsRepository;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.Feature;
import vn.hrmpig.organization.CompanyCreated;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;
import vn.hrmpig.shared.StaleEdits;
import vn.hrmpig.shared.tenant.CurrentTenant;
import vn.hrmpig.shared.tenant.TenantContext;

/** Per-company pseudonymization retention settings (US-52, BR-43, ADR-0015). */
@Service
public class PrivacySettingsService implements ApplicationRunner {

  private final PrivacySettingsRepository settings;
  private final OrganizationFacade orgs;
  private final CurrentTenant tenant;
  private final TransactionTemplate tx;
  private final EmployeeGuard guard;

  PrivacySettingsService(
      PrivacySettingsRepository settings,
      OrganizationFacade orgs,
      CurrentTenant tenant,
      TransactionTemplate tx,
      EmployeeGuard guard) {
    this.settings = settings;
    this.orgs = orgs;
    this.tenant = tenant;
    this.tx = tx;
    this.guard = guard;
  }

  /** Creates default settings in the same transaction as a new company. */
  @EventListener
  public void onCompanyCreated(CompanyCreated event) {
    ensureDefault(event.groupId(), event.companyId());
  }

  @Override
  public void run(ApplicationArguments args) {
    UUID groupId = orgs.groupId();
    tenant.runAs(
        TenantContext.wholeGroup(groupId),
        () ->
            tx.executeWithoutResult(
                status -> orgs.companyIds().forEach(id -> ensureDefault(groupId, id))));
  }

  /** Reads privacy retention settings for {@code companyId}. */
  @Transactional(readOnly = true)
  public PrivacySettingsResponse get(UUID companyId) {
    checkCompany(companyId);
    checkAccess(companyId, Action.VIEW);
    return settings
        .findByCompanyId(companyId)
        .map(s ->
            new PrivacySettingsResponse(companyId, s.getPseudonymizeAfterYears(), s.getVersion()))
        .orElseGet(() -> new PrivacySettingsResponse(companyId, PrivacySettings.DEFAULT_YEARS, 0L));
  }

  /** Updates pseudonymization retention years (1..100) for {@code companyId}. */
  @Transactional
  public PrivacySettingsResponse update(UUID companyId, PrivacySettingsRequest request) {
    checkCompany(companyId);
    checkAccess(companyId, Action.UPDATE);
    PrivacySettings entity =
        settings
            .findByCompanyId(companyId)
            .map(existing -> {
              StaleEdits.check(request.version(), existing.getVersion());
              existing.setPseudonymizeAfterYears(request.pseudonymizeAfterYears());
              return existing;
            })
            .orElseGet(() -> {
              StaleEdits.check(request.version(), 0L);
              return new PrivacySettings(
                  orgs.groupId(), companyId, request.pseudonymizeAfterYears());
            });
    PrivacySettings saved = settings.saveAndFlush(entity);
    return new PrivacySettingsResponse(
        companyId, saved.getPseudonymizeAfterYears(), saved.getVersion());
  }

  private void ensureDefault(UUID groupId, UUID companyId) {
    if (settings.findByCompanyId(companyId).isEmpty()) {
      settings.save(new PrivacySettings(groupId, companyId, PrivacySettings.DEFAULT_YEARS));
    }
  }

  private void checkCompany(UUID companyId) {
    if (!orgs.companyVisible(companyId)) {
      throw new BusinessException(CommonErrorCode.NOT_FOUND, "Company not found");
    }
  }

  private void checkAccess(UUID companyId, Action action) {
    CallerAccess caller = guard.caller();
    boolean allowed =
        caller.systemAdmin()
            || caller.can(companyId, Feature.PRIVACY, action)
            || caller.can(companyId, Feature.EMPLOYEES, action)
            || caller.can(companyId, Feature.ORGANIZATION, action);
    if (!allowed) {
      throw new BusinessException(CommonErrorCode.FORBIDDEN, "Missing privacy settings access");
    }
  }
}
