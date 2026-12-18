package vn.hrmpig.organization.internal.service;

import java.util.List;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.organization.CompanyCreated;
import vn.hrmpig.organization.internal.dto.CompanyRequest;
import vn.hrmpig.organization.internal.dto.CompanyResponse;
import vn.hrmpig.organization.internal.entity.Company;
import vn.hrmpig.organization.internal.entity.CompanySettings;
import vn.hrmpig.organization.internal.repository.CompanyRepository;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;
import vn.hrmpig.shared.StaleEdits;
import vn.hrmpig.shared.tenant.CurrentTenant;

/** Companies of the group (AC3). Only companies of the caller's context are ever visible. */
@Service
public class CompanyService {

  /** Default weekly days off of a new company: Saturday + Sunday (Q5). */
  static final List<Integer> DEFAULT_DAYS_OFF = List.of(6, 7);

  /** Default approval reminder of a new company, in hours (Q5). */
  static final int DEFAULT_REMINDER_HOURS = 24;

  private static final UUID NO_ID = new UUID(0L, 0L);

  private final CompanyRepository companies;
  private final OrganizationCache cache;
  private final CurrentTenant currentTenant;
  private final ApplicationEventPublisher events;

  /** Wires the repository, cache proxy, the tenant context and the event publisher. */
  public CompanyService(
      CompanyRepository companies,
      OrganizationCache cache,
      CurrentTenant currentTenant,
      ApplicationEventPublisher events) {
    this.companies = companies;
    this.cache = cache;
    this.currentTenant = currentTenant;
    this.events = events;
  }

  /** Visible companies by name. */
  @Transactional(readOnly = true)
  public List<CompanyResponse> list() {
    return companies.findAllByOrderByNameAsc().stream().map(CompanyService::toResponse).toList();
  }

  /** One visible company; 404 for unknown or invisible ids alike (RLS checked before cache). */
  @Transactional(readOnly = true)
  public CompanyResponse get(UUID id) {
    if (!companies.existsById(id)) {
      throw new BusinessException(CommonErrorCode.NOT_FOUND, "Company not found");
    }
    OrganizationCache.CompanySettingsSnapshot snapshot = cache.loadCompanySettings(id);
    if (snapshot == null) {
      throw new BusinessException(CommonErrorCode.NOT_FOUND, "Company not found");
    }
    return new CompanyResponse(
        snapshot.id(),
        snapshot.code(),
        snapshot.name(),
        snapshot.employeeCodePrefix(),
        snapshot.daysOffList(),
        snapshot.approvalReminderHours(),
        snapshot.version());
  }

  /** Creates a company of the caller's group with the defaults of Q5; announces it (TASK-015). */
  @Transactional
  public CompanyResponse create(CompanyRequest request) {
    UUID groupId = currentTenant.get().groupId();
    if (groupId == null) {
      throw new BusinessException(CommonErrorCode.FORBIDDEN, "No group in context");
    }
    CompanySettings settings = settings(request, DEFAULT_DAYS_OFF, DEFAULT_REMINDER_HOURS);
    checkUnique(settings, NO_ID);
    Company company = companies.saveAndFlush(new Company(groupId, settings));
    cache.evictCompanySettings(company.getId());
    events.publishEvent(new CompanyCreated(company.getId(), groupId));
    return toResponse(company);
  }

  /** Updates a company; omitted days off / reminder hours keep their value. */
  @Transactional
  public CompanyResponse update(UUID id, CompanyRequest request) {
    Company company = load(id);
    StaleEdits.check(request.version(), company.getVersion());
    List<Integer> daysOff = toList(company.getWeeklyDaysOff());
    CompanySettings settings = settings(request, daysOff, company.getApprovalReminderHours());
    checkUnique(settings, id);
    company.apply(settings);
    CompanyResponse updated = toResponse(companies.saveAndFlush(company));
    cache.evictCompanySettings(id);
    return updated;
  }

  /** Locks a visible company before its unit tree changes (SOLUTION §7b); 404 when invisible. */
  Company lockForTreeChange(UUID id) {
    return companies
        .lockById(id)
        .orElseThrow(() -> new BusinessException(CommonErrorCode.NOT_FOUND, "Company not found"));
  }

  /** The company if the caller may see it. */
  Company load(UUID id) {
    return companies
        .findById(id)
        .orElseThrow(() -> new BusinessException(CommonErrorCode.NOT_FOUND, "Company not found"));
  }

  private void checkUnique(CompanySettings settings, UUID exceptId) {
    if (companies.existsByCodeIgnoreCaseAndIdNot(settings.code(), exceptId)) {
      throw new BusinessException(
          OrganizationErrorCode.COMPANY_CODE_EXISTS, "Company code already exists");
    }
    if (companies.existsByEmployeeCodePrefixAndIdNot(settings.employeeCodePrefix(), exceptId)) {
      throw new BusinessException(
          OrganizationErrorCode.COMPANY_PREFIX_EXISTS, "Employee code prefix already exists");
    }
  }

  private static CompanySettings settings(
      CompanyRequest request, List<Integer> defaultDaysOff, int defaultHours) {
    List<Integer> daysOff =
        request.weeklyDaysOff() == null
            ? defaultDaysOff
            : request.weeklyDaysOff().stream().distinct().sorted().toList();
    short[] days = new short[daysOff.size()];
    for (int i = 0; i < days.length; i++) {
      days[i] = daysOff.get(i).shortValue();
    }
    return new CompanySettings(
        request.code().strip(),
        request.name().strip(),
        request.employeeCodePrefix(),
        days,
        request.approvalReminderHours() == null ? defaultHours : request.approvalReminderHours());
  }

  private static List<Integer> toList(short[] days) {
    Integer[] boxed = new Integer[days.length];
    for (int i = 0; i < days.length; i++) {
      boxed[i] = (int) days[i];
    }
    return List.of(boxed);
  }

  private static CompanyResponse toResponse(Company company) {
    return new CompanyResponse(
        company.getId(),
        company.getCode(),
        company.getName(),
        company.getEmployeeCodePrefix(),
        toList(company.getWeeklyDaysOff()),
        company.getApprovalReminderHours(),
        company.getVersion());
  }
}
