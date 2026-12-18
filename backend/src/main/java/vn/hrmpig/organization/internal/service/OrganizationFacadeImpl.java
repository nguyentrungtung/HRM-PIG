package vn.hrmpig.organization.internal.service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.organization.CompanySummary;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.organization.UnitLink;
import vn.hrmpig.organization.UnitSummary;
import vn.hrmpig.organization.internal.entity.Company;
import vn.hrmpig.organization.internal.entity.CompanySettings;
import vn.hrmpig.organization.internal.entity.Unit;
import vn.hrmpig.organization.internal.repository.CompanyRepository;
import vn.hrmpig.organization.internal.repository.UnitRepository;

/** Delegates the public questions of the organization module; every answer respects RLS. */
@Service
class OrganizationFacadeImpl implements OrganizationFacade {

  private final GroupService groups;
  private final CompanyRepository companies;
  private final UnitRepository units;
  private final OrganizationCache cache;

  OrganizationFacadeImpl(
      GroupService groups,
      CompanyRepository companies,
      UnitRepository units,
      OrganizationCache cache) {
    this.groups = groups;
    this.companies = companies;
    this.units = units;
    this.cache = cache;
  }

  @Override
  public UUID groupId() {
    return groups.groupId();
  }

  @Override
  @Transactional(readOnly = true)
  public List<UUID> companyIds() {
    return companies.findAllIds();
  }

  @Override
  @Transactional(readOnly = true)
  public List<CompanySummary> companies() {
    return companies.findAllByOrderByNameAsc().stream()
        .map(c -> new CompanySummary(c.getId(), c.getCode(), c.getName(), c.getStatus()))
        .toList();
  }

  @Override
  @Transactional(readOnly = true)
  public List<UnitSummary> units(UUID companyId) {
    if (!companies.existsById(companyId)) {
      return List.of();
    }
    return cache.loadUnitTree(companyId).items().stream()
        .map(u -> new UnitSummary(u.id(), u.companyId(), u.parentId(), u.code(), u.name()))
        .toList();
  }

  @Override
  @Transactional(readOnly = true)
  public boolean companyVisible(UUID companyId) {
    return companies.existsById(companyId);
  }

  @Override
  @Transactional(readOnly = true)
  public Map<String, UUID> unitIdsByCode(UUID companyId) {
    if (!companies.existsById(companyId)) {
      return Map.of();
    }
    return cache.loadUnitTree(companyId).items().stream()
        .collect(
            Collectors.toUnmodifiableMap(
                u -> u.code().toLowerCase(Locale.ROOT),
                OrganizationCache.CachedUnit::id,
                (a, b) -> a));
  }

  @Override
  @Transactional(readOnly = true)
  public Map<UUID, String> unitNames(Collection<UUID> unitIds) {
    if (unitIds.isEmpty()) {
      return Map.of();
    }
    return units.findAllById(Set.copyOf(unitIds)).stream()
        .collect(Collectors.toUnmodifiableMap(Unit::getId, Unit::getName, (a, b) -> a));
  }

  @Override
  @Transactional(readOnly = true)
  public Map<UUID, String> companyNames(Collection<UUID> companyIds) {
    if (companyIds.isEmpty()) {
      return Map.of();
    }
    return companies.findAllById(Set.copyOf(companyIds)).stream()
        .collect(Collectors.toUnmodifiableMap(Company::getId, Company::getName, (a, b) -> a));
  }

  @Override
  @Transactional(readOnly = true)
  public Set<UUID> unitIdsMatchingName(String q) {
    if (q == null || q.isBlank()) {
      return Set.of();
    }
    String escaped =
        q.strip()
            .toLowerCase(Locale.ROOT)
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_");
    return Set.copyOf(units.findIdsByNameUnaccent("%" + escaped + "%"));
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<UUID> unitCompanyId(UUID unitId) {
    return units.findCompanyIdById(unitId);
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<String> employeeCodePrefix(UUID companyId) {
    return visibleSettings(companyId)
        .map(OrganizationCache.CompanySettingsSnapshot::employeeCodePrefix);
  }

  @Override
  @Transactional(readOnly = true)
  public Set<UUID> unitSubtree(UUID unitId) {
    return units
        .findPathById(unitId)
        .map(units::findIdsUnderPath)
        .map(Set::copyOf)
        .orElse(Set.of());
  }

  @Override
  @Transactional(readOnly = true)
  public List<UnitLink> unitAncestry(UUID unitId) {
    List<UUID> rootFirst =
        units.findPathById(unitId).stream()
            .flatMap(path -> Arrays.stream(path.split("/")))
            .filter(part -> !part.isEmpty())
            .map(UUID::fromString)
            .toList();
    Map<UUID, Unit> found =
        units.findAllById(rootFirst).stream()
            .collect(Collectors.toMap(Unit::getId, Function.identity()));
    List<UnitLink> chain = new ArrayList<>();
    for (int i = rootFirst.size() - 1; i >= 0; i--) {
      Unit unit = found.get(rootFirst.get(i));
      if (unit != null) {
        chain.add(new UnitLink(unit.getId(), unit.getHeadEmployeeId()));
      }
    }
    return List.copyOf(chain);
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<List<Integer>> weeklyDaysOff(UUID companyId) {
    return visibleSettings(companyId).map(OrganizationCache.CompanySettingsSnapshot::daysOffList);
  }

  @Override
  @Transactional
  public List<Integer> updateWeeklyDaysOff(UUID companyId, List<Integer> daysOff) {
    Company company =
        companies
            .lockById(companyId)
            .orElseThrow(() ->
                new vn.hrmpig.shared.BusinessException(
                    vn.hrmpig.shared.CommonErrorCode.NOT_FOUND, "Company not found"));
    short[] normalized = normalizeDaysOff(daysOff);
    company.apply(
        new CompanySettings(
            company.getCode(),
            company.getName(),
            company.getEmployeeCodePrefix(),
            normalized,
            company.getApprovalReminderHours()));
    companies.saveAndFlush(company);
    cache.evictCompanySettings(companyId);
    return toDayList(company.getWeeklyDaysOff());
  }

  @Override
  @Transactional
  public boolean lockCompany(UUID companyId) {
    return companies.lockById(companyId).isPresent();
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<Integer> approvalReminderHours(UUID companyId) {
    return visibleSettings(companyId)
        .map(OrganizationCache.CompanySettingsSnapshot::approvalReminderHours);
  }

  @Override
  @Transactional(readOnly = true)
  public Map<UUID, Integer> approvalReminderHoursByCompany() {
    return companies.findAll().stream()
        .collect(Collectors.toUnmodifiableMap(Company::getId, Company::getApprovalReminderHours));
  }

  @Override
  @Transactional
  public int updateApprovalReminderHours(UUID companyId, int hours) {
    if (hours < 1 || hours > 168) {
      throw new vn.hrmpig.shared.BusinessException(
          vn.hrmpig.shared.CommonErrorCode.VALIDATION_FAILED,
          "Approval reminder hours must be between 1 and 168");
    }
    Company company =
        companies
            .lockById(companyId)
            .orElseThrow(() ->
                new vn.hrmpig.shared.BusinessException(
                    vn.hrmpig.shared.CommonErrorCode.NOT_FOUND, "Company not found"));
    company.apply(
        new CompanySettings(
            company.getCode(),
            company.getName(),
            company.getEmployeeCodePrefix(),
            company.getWeeklyDaysOff(),
            hours));
    companies.saveAndFlush(company);
    cache.evictCompanySettings(companyId);
    return company.getApprovalReminderHours();
  }

  private Optional<OrganizationCache.CompanySettingsSnapshot> visibleSettings(UUID companyId) {
    if (!companies.existsById(companyId)) {
      return Optional.empty();
    }
    return Optional.ofNullable(cache.loadCompanySettings(companyId));
  }

  private static List<Integer> toDayList(short[] raw) {
    List<Integer> list = new ArrayList<>(raw.length);
    for (short d : raw) {
      list.add((int) d);
    }
    return List.copyOf(list);
  }

  private static short[] normalizeDaysOff(List<Integer> daysOff) {
    if (daysOff == null || daysOff.isEmpty()) {
      throw new vn.hrmpig.shared.BusinessException(
          vn.hrmpig.shared.CommonErrorCode.VALIDATION_FAILED,
          "At least one weekly day off is required");
    }
    List<Integer> sorted = daysOff.stream().distinct().sorted().toList();
    if (sorted.size() > 7 || sorted.stream().anyMatch(d -> d == null || d < 1 || d > 7)) {
      throw new vn.hrmpig.shared.BusinessException(
          vn.hrmpig.shared.CommonErrorCode.VALIDATION_FAILED, "Weekly days off must be in 1..7");
    }
    short[] result = new short[sorted.size()];
    for (int i = 0; i < sorted.size(); i++) {
      result[i] = sorted.get(i).shortValue();
    }
    return result;
  }
}
