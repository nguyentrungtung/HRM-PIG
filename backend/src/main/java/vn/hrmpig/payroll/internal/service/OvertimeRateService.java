package vn.hrmpig.payroll.internal.service;

import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.identity.Action;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.payroll.OvertimeRatesDto;
import vn.hrmpig.payroll.internal.dto.OvertimeRatesRequest;
import vn.hrmpig.payroll.internal.dto.OvertimeRatesResponse;
import vn.hrmpig.payroll.internal.entity.OvertimeRate;
import vn.hrmpig.payroll.internal.repository.OvertimeRateRepository;
import vn.hrmpig.shared.StaleEdits;

/** Manages company overtime multipliers (BR-27, default 150%/200%/300%). */
@Service
public class OvertimeRateService {

  private final OvertimeRateRepository repository;
  private final OrganizationFacade organization;
  private final PayrollGuard guard;

  OvertimeRateService(
      OvertimeRateRepository repository, OrganizationFacade organization, PayrollGuard guard) {
    this.repository = repository;
    this.organization = organization;
    this.guard = guard;
  }

  /** Reads the company overtime multipliers, returning Labour Code defaults when unset. */
  @Transactional(readOnly = true)
  public OvertimeRatesResponse get(UUID companyId) {
    guard.require(companyId, Action.VIEW);
    Optional<OvertimeRate> saved = repository.findByCompanyId(companyId);
    return saved
        .map(r ->
            new OvertimeRatesResponse(
                companyId,
                r.getWeekdayRate(),
                r.getWeeklyOffRate(),
                r.getHolidayRate(),
                r.getVersion()))
        .orElseGet(() ->
            new OvertimeRatesResponse(
                companyId,
                OvertimeRate.DEFAULT_WEEKDAY,
                OvertimeRate.DEFAULT_WEEKLY_OFF,
                OvertimeRate.DEFAULT_HOLIDAY,
                null));
  }

  /** Saves company overtime multipliers with optimistic locking. */
  @Transactional
  public OvertimeRatesResponse update(UUID companyId, OvertimeRatesRequest request) {
    guard.require(companyId, Action.UPDATE);
    organization.lockCompany(companyId);
    Optional<OvertimeRate> existing = repository.findByCompanyId(companyId);
    existing.ifPresent(rate -> StaleEdits.check(request.version(), rate.getVersion()));
    OvertimeRate entity =
        existing.orElseGet(() -> new OvertimeRate(organization.groupId(), companyId));
    entity.update(request.weekdayRate(), request.weeklyOffRate(), request.holidayRate());
    OvertimeRate saved = repository.saveAndFlush(entity);
    return new OvertimeRatesResponse(
        companyId,
        saved.getWeekdayRate(),
        saved.getWeeklyOffRate(),
        saved.getHolidayRate(),
        saved.getVersion());
  }

  /** Internal lookup without caller check. */
  OvertimeRatesDto ratesForCompany(UUID companyId) {
    return repository
        .findByCompanyId(companyId)
        .map(
            r -> new OvertimeRatesDto(r.getWeekdayRate(), r.getWeeklyOffRate(), r.getHolidayRate()))
        .orElseGet(() ->
            new OvertimeRatesDto(
                OvertimeRate.DEFAULT_WEEKDAY,
                OvertimeRate.DEFAULT_WEEKLY_OFF,
                OvertimeRate.DEFAULT_HOLIDAY));
  }
}
