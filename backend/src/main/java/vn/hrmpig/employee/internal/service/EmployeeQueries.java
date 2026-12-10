package vn.hrmpig.employee.internal.service;

import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.employee.internal.dto.EmployeeFilter;
import vn.hrmpig.employee.internal.dto.EmployeeListItem;
import vn.hrmpig.employee.internal.dto.EmployeeResponse;
import vn.hrmpig.employee.internal.entity.Employee;
import vn.hrmpig.employee.internal.repository.EmployeeRepository;
import vn.hrmpig.identity.Action;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;
import vn.hrmpig.shared.PageResponse;

/**
 * Reads employee records (US-02 AC3, AC4; US-05). Opening a record that shows sensitive fields in
 * full writes the audit log, so these reads are read-write transactions.
 */
@Service
public class EmployeeQueries {

  private final EmployeeRepository employees;
  private final EmployeeGuard guard;
  private final EmployeeAuditor auditor;
  private final OrganizationFacade organization;

  EmployeeQueries(
      EmployeeRepository employees,
      EmployeeGuard guard,
      EmployeeAuditor auditor,
      OrganizationFacade organization) {
    this.employees = employees;
    this.guard = guard;
    this.auditor = auditor;
    this.organization = organization;
  }

  /**
   * One record, masked unless the caller may see sensitive fields.
   *
   * @param id record id
   * @return the record
   */
  @Transactional
  public EmployeeResponse get(UUID id) {
    Employee employee =
        employees
            .findById(id)
            .orElseThrow(() -> new BusinessException(CommonErrorCode.NOT_FOUND, "No such record"));
    guard.check(
        Action.VIEW, employee.getCompanyId(), employee.getUnitId(), employee.getAccountId());
    return view(employee);
  }

  /**
   * The caller's own record, sensitive fields in full (US-05; logged too).
   *
   * @return the record
   */
  @Transactional
  public EmployeeResponse me() {
    Employee employee =
        employees
            .findByAccountId(guard.caller().accountId())
            .orElseThrow(() ->
                new BusinessException(
                    EmployeeErrorCode.PROFILE_NOT_LINKED, "No employee record for you"));
    return view(employee);
  }

  /**
   * Records in the caller's data scope, sorted by code; never sensitive fields (AC7).
   *
   * @param filter optional filters
   * @param page zero-based page
   * @param size page size, at most {@link PageResponse#MAX_SIZE}
   * @return one page
   */
  @Transactional(readOnly = true)
  public PageResponse<EmployeeListItem> list(EmployeeFilter filter, int page, int size) {
    Specification<Employee> spec =
        guard
            .visible()
            .and(equal("companyId", filter.companyId()))
            .and(units(filter.unitId()))
            .and(equal("status", filter.status()))
            .and(matching(filter.q()));
    PageRequest request =
        PageRequest.of(
            Math.max(page, 0), Math.clamp(size, 1, PageResponse.MAX_SIZE), Sort.by("code"));
    return PageResponse.from(employees.findAll(spec, request).map(EmployeeMapper::toListItem));
  }

  private EmployeeResponse view(Employee employee) {
    boolean shown = guard.showsSensitive(employee);
    if (shown) {
      auditor.viewed(employee);
    }
    return EmployeeMapper.toResponse(employee, !shown);
  }

  private static Specification<Employee> equal(String attribute, Object value) {
    return (root, query, cb) -> value == null ? null : cb.equal(root.get(attribute), value);
  }

  private Specification<Employee> units(UUID unitId) {
    if (unitId == null) {
      return (root, query, cb) -> null;
    }
    Set<UUID> subtree = organization.unitSubtree(unitId);
    return (root, query, cb) ->
        subtree.isEmpty() ? cb.disjunction() : root.get("unitId").in(subtree);
  }

  private static Specification<Employee> matching(String q) {
    if (q == null || q.isBlank()) {
      return (root, query, cb) -> null;
    }
    String pattern =
        "%"
            + q.strip()
                .toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_")
            + "%";
    return (root, query, cb) ->
        cb.or(
            cb.like(cb.lower(root.get("fullName")), pattern, '\\'),
            cb.like(cb.lower(root.get("code")), pattern, '\\'));
  }
}
