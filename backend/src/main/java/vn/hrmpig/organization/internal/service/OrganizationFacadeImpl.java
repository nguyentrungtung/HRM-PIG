package vn.hrmpig.organization.internal.service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.organization.UnitLink;
import vn.hrmpig.organization.internal.entity.Company;
import vn.hrmpig.organization.internal.entity.Unit;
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
}
