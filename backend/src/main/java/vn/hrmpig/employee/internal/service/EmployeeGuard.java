package vn.hrmpig.employee.internal.service;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Component;
import vn.hrmpig.employee.internal.entity.Employee;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.CurrentAccess;
import vn.hrmpig.identity.DataScope.CompanyReach;
import vn.hrmpig.identity.Feature;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;

/**
 * Who may do what with employee records (TASK-017 Q2): the EMPLOYEES right in the record's company
 * and the record inside the caller's data scope; sensitive fields need SENSITIVE:VIEW there, or
 * being the record's own account (US-05).
 */
@Component
public class EmployeeGuard {

  private static final CompanyReach WHOLE_COMPANY = new CompanyReach(true, Set.of(), false);

  private final CurrentAccess currentAccess;
  private final OrganizationFacade organization;

  EmployeeGuard(CurrentAccess currentAccess, OrganizationFacade organization) {
    this.currentAccess = currentAccess;
    this.organization = organization;
  }

  /** The caller; 401 outside an authenticated request. */
  public CallerAccess caller() {
    return currentAccess
        .get()
        .orElseThrow(() -> new BusinessException(CommonErrorCode.UNAUTHENTICATED));
  }

  /** 403 unless the caller may {@code action} a record of {@code companyId} in {@code unitId}. */
  public void check(Action action, UUID companyId, UUID unitId, UUID ownerAccountId) {
    CallerAccess caller = caller();
    if (!caller.can(companyId, Feature.EMPLOYEES, action)
        || !caller.reaches(companyId, unitId, ownerAccountId)) {
      throw new BusinessException(CommonErrorCode.FORBIDDEN, "Outside your rights or data scope");
    }
  }

  /** 422 unless {@code unitId} is a unit of {@code companyId}. */
  void checkUnit(UUID companyId, UUID unitId) {
    if (!organization.unitCompanyId(unitId).map(companyId::equals).orElse(false)) {
      throw new BusinessException(
          EmployeeErrorCode.INVALID_UNIT, "The unit does not belong to the company");
    }
  }

  /**
   * 403 unless the caller sees {@code employee} unmasked: an editor who sees masks could only send
   * them back, or overwrite sensitive values blind (e.g. the bank account salaries go to).
   */
  void checkSeesSensitive(Employee employee) {
    if (!showsSensitive(employee)) {
      throw new BusinessException(
          CommonErrorCode.FORBIDDEN, "Changing a record needs the right to see sensitive data");
    }
  }

  /** Whether the caller sees the sensitive fields of {@code employee} unmasked. */
  boolean showsSensitive(Employee employee) {
    CallerAccess caller = caller();
    return caller.canViewSensitive(employee.getCompanyId())
        || caller.accountId().equals(employee.getAccountId());
  }

  /** Rows the caller may list: per company, the EMPLOYEES:VIEW right and the data scope. */
  Specification<Employee> visible() {
    CallerAccess caller = caller();
    if (caller.systemAdmin()) {
      return (root, query, cb) -> cb.conjunction();
    }
    Set<UUID> companies = new HashSet<>(caller.companyAuthorities().keySet());
    companies.addAll(caller.scope().companyIds());
    return (root, query, cb) -> {
      List<Predicate> reachable = new ArrayList<>();
      for (UUID company : companies) {
        CompanyReach reach =
            caller.scope().wholeGroup() ? WHOLE_COMPANY : caller.scope().companies().get(company);
        if (reach != null && caller.can(company, Feature.EMPLOYEES, Action.VIEW)) {
          reachable.add(
              cb.and(
                  cb.equal(root.get("companyId"), company),
                  inside(reach, caller.accountId(), root, cb)));
        }
      }
      return cb.or(reachable.toArray(Predicate[]::new));
    };
  }

  private static Predicate inside(
      CompanyReach reach, UUID accountId, Root<Employee> root, CriteriaBuilder cb) {
    if (reach.wholeCompany()) {
      return cb.conjunction();
    }
    List<Predicate> parts = new ArrayList<>();
    if (!reach.unitIds().isEmpty()) {
      parts.add(root.get("unitId").in(reach.unitIds()));
    }
    if (reach.self()) {
      parts.add(cb.equal(root.get("accountId"), accountId));
    }
    return cb.or(parts.toArray(Predicate[]::new));
  }
}
