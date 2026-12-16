package vn.hrmpig.employee.internal.service;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import vn.hrmpig.employee.EmployeeStatus;
import vn.hrmpig.employee.internal.dto.DirectoryEntry;
import vn.hrmpig.employee.internal.dto.DirectoryEntry.ConcurrentPost;
import vn.hrmpig.employee.internal.dto.DirectoryFilter;
import vn.hrmpig.employee.internal.entity.Assignment;
import vn.hrmpig.employee.internal.entity.AssignmentKind;
import vn.hrmpig.employee.internal.entity.Employee;
import vn.hrmpig.employee.internal.repository.AssignmentRepository;
import vn.hrmpig.employee.internal.repository.EmployeeRepository;
import vn.hrmpig.employee.internal.service.assignment.WorkDay;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.PageResponse;
import vn.hrmpig.shared.tenant.CurrentTenant;
import vn.hrmpig.shared.tenant.TenantContext;

/**
 * Group-wide internal employee directory (US-28, BR-25, BR-05, TASK-042). Runs outside
 * {@code @Transactional} so {@code wholeGroup} opens a fresh read-only connection with group-wide
 * RLS.
 */
@Service
@SuppressWarnings("PMD.ExcessiveImports")
public class DirectoryService {

  private static final int MAX_QUERY_LENGTH = 100;

  private final EmployeeRepository employees;
  private final AssignmentRepository assignments;
  private final OrganizationFacade organization;
  private final CurrentTenant currentTenant;
  private final TransactionTemplate readOnlyTx;
  private final Clock clock;

  /** Wires repositories, organization facade, tenant context, transaction template, and clock. */
  public DirectoryService(
      EmployeeRepository employees,
      AssignmentRepository assignments,
      OrganizationFacade organization,
      CurrentTenant currentTenant,
      PlatformTransactionManager transactionManager,
      Clock clock) {
    this.employees = employees;
    this.assignments = assignments;
    this.organization = organization;
    this.currentTenant = currentTenant;
    this.readOnlyTx = new TransactionTemplate(transactionManager);
    this.readOnlyTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    this.readOnlyTx.setReadOnly(true);
    this.clock = clock;
  }

  /** Searches active employees across the group without exposing sensitive fields. */
  public PageResponse<DirectoryEntry> search(DirectoryFilter filter, int page, int size) {
    return currentTenant.callAs(
        TenantContext.wholeGroup(organization.groupId()),
        () -> readOnlyTx.execute(status -> queryDirectory(filter, page, size)));
  }

  private PageResponse<DirectoryEntry> queryDirectory(DirectoryFilter filter, int page, int size) {
    LocalDate today = WorkDay.today(clock);
    PageRequest request =
        PageRequest.of(
            Math.max(page, 0),
            Math.clamp(size, 1, PageResponse.MAX_SIZE),
            Sort.by(Sort.Order.asc("fullName"), Sort.Order.asc("id")));

    Set<UUID> targetUnits = resolveTargetUnits(filter);
    if (filter.unitId() != null && targetUnits.isEmpty()) {
      return emptyPage(request);
    }
    String q = normalizeQuery(filter.q());
    Set<UUID> matchingUnitIds = q == null ? Set.of() : organization.unitIdsMatchingName(q);

    Specification<Employee> spec = buildSpec(filter, today, targetUnits, q, matchingUnitIds);
    Page<Employee> found = employees.findAll(spec, request);
    if (found.isEmpty()) {
      return emptyPage(request);
    }
    return hydrateEntries(found, today);
  }

  private Set<UUID> resolveTargetUnits(DirectoryFilter filter) {
    if (filter.unitId() == null) {
      return Set.of();
    }
    return filter.includeSubunitsOrDefault()
        ? organization.unitSubtree(filter.unitId())
        : Set.of(filter.unitId());
  }

  private Specification<Employee> buildSpec(
      DirectoryFilter filter,
      LocalDate today,
      Set<UUID> targetUnits,
      String q,
      Set<UUID> matchingUnitIds) {
    Specification<Employee> spec =
        (root, query, cb) ->
            cb.and(
                cb.equal(root.get("status"), EmployeeStatus.ACTIVE),
                cb.lessThanOrEqualTo(root.get("hireDate"), today));
    if (filter.companyId() != null) {
      spec = spec.and((root, query, cb) -> cb.equal(root.get("companyId"), filter.companyId()));
    }
    if (!targetUnits.isEmpty()) {
      spec = spec.and((root, query, cb) -> unitOrConcurrentIn(root, query, cb, targetUnits, today));
    }
    if (q != null) {
      String pattern = likePattern(q);
      spec =
          spec.and((root, query, cb) ->
              matchesKeyword(root, query, cb, pattern, matchingUnitIds, today));
    }
    return spec;
  }

  private static Predicate unitOrConcurrentIn(
      Root<Employee> root,
      CriteriaQuery<?> query,
      CriteriaBuilder cb,
      Set<UUID> targetUnits,
      LocalDate today) {
    Subquery<UUID> sub = query.subquery(UUID.class);
    Root<Assignment> a = sub.from(Assignment.class);
    sub.select(a.get("id"));
    sub.where(activeConcurrentPredicates(a, root, cb, today), a.get("unitId").in(targetUnits));
    return cb.or(root.get("unitId").in(targetUnits), cb.exists(sub));
  }

  private static Predicate matchesKeyword(
      Root<Employee> root,
      CriteriaQuery<?> query,
      CriteriaBuilder cb,
      String pattern,
      Set<UUID> matchingUnitIds,
      LocalDate today) {
    List<Predicate> ors = new ArrayList<>();
    ors.add(likeUnaccent(cb, root.get("fullName"), pattern));
    ors.add(likeUnaccent(cb, root.get("jobTitle"), pattern));
    ors.add(likeUnaccent(cb, root.get("email"), pattern));
    ors.add(likeUnaccent(cb, root.get("phone"), pattern));
    if (!matchingUnitIds.isEmpty()) {
      ors.add(root.get("unitId").in(matchingUnitIds));
    }
    Subquery<UUID> sub = query.subquery(UUID.class);
    Root<Assignment> a = sub.from(Assignment.class);
    sub.select(a.get("id"));
    Predicate concurrentTitle = likeUnaccent(cb, a.get("jobTitle"), pattern);
    Predicate concurrentMatch =
        matchingUnitIds.isEmpty()
            ? concurrentTitle
            : cb.or(concurrentTitle, a.get("unitId").in(matchingUnitIds));
    sub.where(activeConcurrentPredicates(a, root, cb, today), concurrentMatch);
    ors.add(cb.exists(sub));
    return cb.or(ors.toArray(Predicate[]::new));
  }

  private static Predicate activeConcurrentPredicates(
      Root<Assignment> a, Root<Employee> root, CriteriaBuilder cb, LocalDate today) {
    return cb.and(
        cb.equal(a.get("employeeId"), root.get("id")),
        cb.equal(a.get("kind"), AssignmentKind.CONCURRENT),
        cb.lessThanOrEqualTo(a.get("startDate"), today),
        cb.or(cb.isNull(a.get("endDate")), cb.greaterThanOrEqualTo(a.get("endDate"), today)));
  }

  private static Predicate likeUnaccent(
      CriteriaBuilder cb, Expression<String> column, String pattern) {
    Expression<String> normalizedCol = cb.function("unaccent", String.class, cb.lower(column));
    Expression<String> normalizedPat = cb.function("unaccent", String.class, cb.literal(pattern));
    return cb.like(normalizedCol, normalizedPat, '\\');
  }

  private PageResponse<DirectoryEntry> hydrateEntries(Page<Employee> found, LocalDate today) {
    List<Employee> list = found.getContent();
    List<UUID> employeeIds = list.stream().map(Employee::getId).toList();
    List<Assignment> concurrents =
        assignments.findActiveConcurrentByEmployeeIds(employeeIds, today);

    Set<UUID> unitIds = new HashSet<>();
    Set<UUID> companyIds = new HashSet<>();
    for (Employee e : list) {
      unitIds.add(e.getUnitId());
      companyIds.add(e.getCompanyId());
    }
    for (Assignment a : concurrents) {
      unitIds.add(a.getUnitId());
    }

    Map<UUID, String> unitNames = organization.unitNames(unitIds);
    Map<UUID, String> companyNames = organization.companyNames(companyIds);
    Map<UUID, List<ConcurrentPost>> concurrentByEmployee =
        concurrents.stream()
            .collect(
                Collectors.groupingBy(
                    Assignment::getEmployeeId,
                    Collectors.mapping(
                        a ->
                            new ConcurrentPost(
                                a.getUnitId(),
                                unitNames.getOrDefault(a.getUnitId(), ""),
                                a.getJobTitle()),
                        Collectors.toList())));

    return PageResponse.from(
        found.map(e ->
            new DirectoryEntry(
                e.getId(),
                e.getFullName(),
                e.getJobTitle(),
                e.getUnitId(),
                unitNames.getOrDefault(e.getUnitId(), ""),
                e.getCompanyId(),
                companyNames.getOrDefault(e.getCompanyId(), ""),
                e.getEmail(),
                e.getPhone(),
                concurrentByEmployee.getOrDefault(e.getId(), List.of()))));
  }

  static String likePattern(String q) {
    String escaped =
        q.strip()
            .toLowerCase(Locale.ROOT)
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_");
    return "%" + escaped + "%";
  }

  private static String normalizeQuery(String q) {
    if (q == null || q.isBlank()) {
      return null;
    }
    String trimmed = q.strip();
    return trimmed.length() > MAX_QUERY_LENGTH ? trimmed.substring(0, MAX_QUERY_LENGTH) : trimmed;
  }

  private static PageResponse<DirectoryEntry> emptyPage(PageRequest request) {
    return new PageResponse<>(List.of(), request.getPageNumber(), request.getPageSize(), 0, 0);
  }
}
