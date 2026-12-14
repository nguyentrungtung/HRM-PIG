package vn.hrmpig.advance.internal.service;

import java.util.UUID;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import vn.hrmpig.advance.internal.dto.AdvanceSettingsRequest;
import vn.hrmpig.advance.internal.dto.AdvanceSettingsResponse;
import vn.hrmpig.advance.internal.entity.AdvanceSettings;
import vn.hrmpig.advance.internal.repository.AdvanceSettingsRepository;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.organization.CompanyCreated;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;
import vn.hrmpig.shared.StaleEdits;
import vn.hrmpig.shared.tenant.CurrentTenant;
import vn.hrmpig.shared.tenant.TenantContext;

/** Per-company settlement deadline settings (BR-45, default 15 days). */
@Service
public class AdvanceSettingsService implements ApplicationRunner {

  private final AdvanceSettingsRepository settings;
  private final OrganizationFacade orgs;
  private final CurrentTenant tenant;
  private final TransactionTemplate tx;
  private final AdvanceGuard guard;

  AdvanceSettingsService(
      AdvanceSettingsRepository settings,
      OrganizationFacade orgs,
      CurrentTenant tenant,
      TransactionTemplate tx,
      AdvanceGuard guard) {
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

  /** Reads settlement deadline settings for {@code companyId}. */
  @Transactional(readOnly = true)
  public AdvanceSettingsResponse get(UUID companyId) {
    checkCompany(companyId);
    CallerAccess caller = guard.caller();
    if (!caller.can(companyId, vn.hrmpig.identity.Feature.ADVANCES, Action.VIEW)
        && !caller.can(companyId, vn.hrmpig.identity.Feature.ADVANCES, Action.CREATE)) {
      throw new BusinessException(CommonErrorCode.FORBIDDEN, "Missing ADVANCES right");
    }
    return settings
        .findByCompanyId(companyId)
        .map(s -> new AdvanceSettingsResponse(companyId, s.getSettlementDays(), s.getVersion()))
        .orElseGet(() ->
            new AdvanceSettingsResponse(companyId, AdvanceSettings.DEFAULT_SETTLEMENT_DAYS, 0L));
  }

  /** Updates settlement deadline days for {@code companyId} (requires {@code ADVANCES:UPDATE}). */
  @Transactional
  public AdvanceSettingsResponse update(UUID companyId, AdvanceSettingsRequest request) {
    checkCompany(companyId);
    guard.require(companyId, Action.UPDATE);
    AdvanceSettings entity =
        settings
            .findByCompanyId(companyId)
            .map(existing -> {
              StaleEdits.check(request.version(), existing.getVersion());
              existing.setSettlementDays(request.settlementDays());
              return existing;
            })
            .orElseGet(
                () -> new AdvanceSettings(orgs.groupId(), companyId, request.settlementDays()));
    AdvanceSettings saved = settings.saveAndFlush(entity);
    return new AdvanceSettingsResponse(companyId, saved.getSettlementDays(), saved.getVersion());
  }

  /** Configured settlement days of {@code companyId} (default 15). */
  @Transactional(readOnly = true)
  public int settlementDaysFor(UUID companyId) {
    return settings
        .findByCompanyId(companyId)
        .map(AdvanceSettings::getSettlementDays)
        .orElse(AdvanceSettings.DEFAULT_SETTLEMENT_DAYS);
  }

  private void ensureDefault(UUID groupId, UUID companyId) {
    if (settings.findByCompanyId(companyId).isEmpty()) {
      settings.save(
          new AdvanceSettings(groupId, companyId, AdvanceSettings.DEFAULT_SETTLEMENT_DAYS));
    }
  }

  private void checkCompany(UUID companyId) {
    if (!orgs.companyVisible(companyId)) {
      throw new BusinessException(CommonErrorCode.NOT_FOUND, "Company not found");
    }
  }
}
