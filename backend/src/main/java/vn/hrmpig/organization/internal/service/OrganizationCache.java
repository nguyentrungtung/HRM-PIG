package vn.hrmpig.organization.internal.service;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;
import vn.hrmpig.organization.internal.entity.Company;
import vn.hrmpig.organization.internal.entity.Unit;
import vn.hrmpig.organization.internal.entity.UnitType;
import vn.hrmpig.organization.internal.repository.CompanyRepository;
import vn.hrmpig.organization.internal.repository.UnitRepository;
import vn.hrmpig.shared.cache.CacheNames;

/**
 * Dedicated Spring Cache proxy for organization data ({@code org-unit-tree} and {@code
 * company-settings}, ADR-0011). Callers MUST verify company visibility via RLS before reading so
 * cached snapshots can never bypass tenant isolation (ADR-0003). Mutable {@link ArrayList} fields
 * are used in snapshots for Jackson 3 polymorphic Redis serialization compatibility.
 */
@Component
class OrganizationCache {

  private final CompanyRepository companies;
  private final UnitRepository units;

  OrganizationCache(CompanyRepository companies, UnitRepository units) {
    this.companies = companies;
    this.units = units;
  }

  @Cacheable(cacheNames = CacheNames.ORG_UNIT_TREE, key = "#companyId")
  UnitTreeSnapshot loadUnitTree(UUID companyId) {
    ArrayList<CachedUnit> items = new ArrayList<>();
    for (Unit u : units.findByCompanyIdOrderByNameAsc(companyId)) {
      items.add(
          new CachedUnit(
              u.getId(),
              u.getCompanyId(),
              u.getParentId(),
              u.getCode(),
              u.getName(),
              u.getType(),
              u.getHeadEmployeeId(),
              u.getVersion()));
    }
    return new UnitTreeSnapshot(items);
  }

  @CacheEvict(cacheNames = CacheNames.ORG_UNIT_TREE, key = "#companyId")
  void evictUnitTree(UUID companyId) {
    // Eviction executed by Spring Cache after transaction commit (transactionAware).
  }

  @Cacheable(
      cacheNames = CacheNames.COMPANY_SETTINGS,
      key = "#companyId",
      unless = "#result == null")
  CompanySettingsSnapshot loadCompanySettings(UUID companyId) {
    return companies.findById(companyId).map(OrganizationCache::toSnapshot).orElse(null);
  }

  @CacheEvict(cacheNames = CacheNames.COMPANY_SETTINGS, key = "#companyId")
  void evictCompanySettings(UUID companyId) {
    // Eviction executed by Spring Cache after transaction commit (transactionAware).
  }

  private static CompanySettingsSnapshot toSnapshot(Company company) {
    ArrayList<Integer> days = new ArrayList<>();
    for (short d : company.getWeeklyDaysOff()) {
      days.add((int) d);
    }
    return new CompanySettingsSnapshot(
        company.getId(),
        company.getCode(),
        company.getName(),
        company.getEmployeeCodePrefix(),
        days,
        company.getApprovalReminderHours(),
        company.getVersion());
  }

  /** Cached {@code org_unit} columns only (head employee display names are resolved outside). */
  record CachedUnit(
      UUID id,
      UUID companyId,
      UUID parentId,
      String code,
      String name,
      UnitType type,
      UUID headEmployeeId,
      long version) {}

  /** Concrete wrapper using {@link ArrayList} for Jackson 3 polymorphic Redis serialization. */
  record UnitTreeSnapshot(ArrayList<CachedUnit> units) {
    List<CachedUnit> items() {
      return units == null ? List.of() : List.copyOf(units);
    }
  }

  /** Cached company settings snapshot using {@link ArrayList} for Jackson 3 compatibility. */
  record CompanySettingsSnapshot(
      UUID id,
      String code,
      String name,
      String employeeCodePrefix,
      ArrayList<Integer> weeklyDaysOff,
      int approvalReminderHours,
      long version) {
    List<Integer> daysOffList() {
      return weeklyDaysOff == null ? List.of() : List.copyOf(weeklyDaysOff);
    }
  }
}
