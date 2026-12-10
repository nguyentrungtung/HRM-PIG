package vn.hrmpig.organization.internal.service;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.organization.internal.entity.Company;
import vn.hrmpig.organization.internal.repository.CompanyRepository;
import vn.hrmpig.organization.internal.repository.UnitRepository;

/** Delegates the public questions of the organization module; every answer respects RLS. */
@Service
class OrganizationFacadeImpl implements OrganizationFacade {

  private final GroupService groups;
  private final CompanyRepository companies;
  private final UnitRepository units;

  OrganizationFacadeImpl(GroupService groups, CompanyRepository companies, UnitRepository units) {
    this.groups = groups;
    this.companies = companies;
    this.units = units;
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
  public boolean companyVisible(UUID companyId) {
    return companies.existsById(companyId);
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<UUID> unitCompanyId(UUID unitId) {
    return units.findCompanyIdById(unitId);
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<String> employeeCodePrefix(UUID companyId) {
    return companies.findById(companyId).map(Company::getEmployeeCodePrefix);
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
}
