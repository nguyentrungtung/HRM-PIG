package vn.hrmpig.employee.internal.service;

import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.hrmpig.employee.internal.repository.EmployeeRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;
import vn.hrmpig.shared.crypto.BlindIndex;

/** Identifiers of a record: the employee code (BR-04) and the national id blind index. */
@Component
class EmployeeKeys {

  private static final String CODE_FORMAT = "%s%05d";

  private final EmployeeRepository employees;
  private final OrganizationFacade organization;
  private final BlindIndex blindIndex;

  EmployeeKeys(
      EmployeeRepository employees, OrganizationFacade organization, BlindIndex blindIndex) {
    this.employees = employees;
    this.organization = organization;
    this.blindIndex = blindIndex;
  }

  /** The group of the installation. */
  UUID groupId() {
    return organization.groupId();
  }

  /** Next code of the company, e.g. PIG00001 (Q1: prefix + 5 digits); 404 for unseen companies. */
  String nextCode(UUID companyId) {
    String prefix =
        organization
            .employeeCodePrefix(companyId)
            .orElseThrow(() -> new BusinessException(CommonErrorCode.NOT_FOUND, "No such company"));
    return CODE_FORMAT.formatted(prefix, employees.nextNumber(companyId, groupId()));
  }

  /** Blind index of a national id, for the group-wide uniqueness of BR-04. */
  String nationalIdIndex(String nationalId) {
    return blindIndex.of(nationalId);
  }
}
