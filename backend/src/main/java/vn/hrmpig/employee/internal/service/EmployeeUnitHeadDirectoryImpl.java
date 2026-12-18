package vn.hrmpig.employee.internal.service;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.employee.EmployeeStatus;
import vn.hrmpig.employee.internal.entity.Employee;
import vn.hrmpig.employee.internal.repository.EmployeeRepository;
import vn.hrmpig.organization.UnitHeadDirectory;

/** SPI implementation answering who may head an organization unit and their display names. */
@Service
class EmployeeUnitHeadDirectoryImpl implements UnitHeadDirectory {

  private final EmployeeRepository employees;

  EmployeeUnitHeadDirectoryImpl(EmployeeRepository employees) {
    this.employees = employees;
  }

  @Override
  @Transactional(readOnly = true)
  public boolean mayHead(UUID companyId, UUID employeeId) {
    return employees
        .findById(employeeId)
        .filter(e -> e.getCompanyId().equals(companyId))
        .filter(e -> e.getStatus() == EmployeeStatus.ACTIVE)
        .isPresent();
  }

  @Override
  @Transactional(readOnly = true)
  public Map<UUID, String> names(Collection<UUID> employeeIds) {
    if (employeeIds.isEmpty()) {
      return Map.of();
    }
    return employees.findAllById(employeeIds).stream()
        .collect(Collectors.toMap(Employee::getId, Employee::getFullName));
  }

  @Override
  @Transactional(readOnly = true)
  public Map<UUID, String> activeNames(Collection<UUID> employeeIds, LocalDate onDate) {
    if (employeeIds.isEmpty()) {
      return Map.of();
    }
    return employees.findActiveNamesByIdsOnDate(employeeIds, onDate).stream()
        .collect(
            Collectors.toMap(
                EmployeeRepository.IdName::getId, EmployeeRepository.IdName::getFullName));
  }
}
