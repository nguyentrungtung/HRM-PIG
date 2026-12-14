package vn.hrmpig.employee.internal.service.assignment;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import vn.hrmpig.audit.AuditAction;
import vn.hrmpig.audit.AuditEntry;
import vn.hrmpig.audit.AuditFacade;
import vn.hrmpig.employee.EmployeeStatus;
import vn.hrmpig.employee.internal.dto.AssignmentEndRequest;
import vn.hrmpig.employee.internal.dto.AssignmentResponse;
import vn.hrmpig.employee.internal.dto.ConcurrentPostRequest;
import vn.hrmpig.employee.internal.dto.TransferRequest;
import vn.hrmpig.employee.internal.entity.Assignment;
import vn.hrmpig.employee.internal.entity.AssignmentKind;
import vn.hrmpig.employee.internal.entity.AssignmentStatus;
import vn.hrmpig.employee.internal.entity.Employee;
import vn.hrmpig.employee.internal.repository.AssignmentRepository;
import vn.hrmpig.employee.internal.repository.EmployeeRepository;
import vn.hrmpig.employee.internal.service.EmployeeErrorCode;
import vn.hrmpig.employee.internal.service.EmployeeGuard;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;
import vn.hrmpig.shared.StaleEdits;
import vn.hrmpig.shared.tenant.CurrentTenant;
import vn.hrmpig.shared.tenant.TenantContext;

/**
 * Work history of an employee (FR-05, TASK-018): transfers inside the company and concurrent posts.
 * Viewing needs EMPLOYEES:VIEW on the record, changes EMPLOYEES:UPDATE on the record and on the
 * target unit; changes of one employee run under a lock on the record.
 */
@Service
@SuppressWarnings({"PMD.ExcessiveImports", "PMD.CouplingBetweenObjects"})
public class AssignmentService {

  static final String ENTITY_TYPE = "ASSIGNMENT";

  private final AssignmentRepository assignments;
  private final EmployeeRepository employees;
  private final EmployeeGuard guard;
  private final PostMover mover;
  private final PostRules rules;
  private final AssignmentViews views;
  private final AuditFacade audit;
  private final OrganizationFacade organization;
  private final CurrentTenant tenant;
  private final TransactionTemplate ownTransaction;
  private final Clock clock;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  AssignmentService(
      AssignmentRepository assignments,
      EmployeeRepository employees,
      EmployeeGuard guard,
      PostMover mover,
      PostRules rules,
      AssignmentViews views,
      AuditFacade audit,
      OrganizationFacade organization,
      CurrentTenant tenant,
      PlatformTransactionManager transactionManager,
      Clock clock) {
    this.assignments = assignments;
    this.employees = employees;
    this.guard = guard;
    this.mover = mover;
    this.rules = rules;
    this.views = views;
    this.audit = audit;
    this.organization = organization;
    this.tenant = tenant;
    // own transaction: the group-wide tenant context applies when the connection is taken
    this.ownTransaction = new TransactionTemplate(transactionManager);
    this.ownTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    this.clock = clock;
  }

  /** History of a visible employee, oldest first. */
  @Transactional(readOnly = true)
  public List<AssignmentResponse> list(UUID employeeId) {
    Employee employee =
        employees
            .findById(employeeId)
            .orElseThrow(() -> new BusinessException(CommonErrorCode.NOT_FOUND, "No such record"));
    checkRight(Action.VIEW, employee);
    return views.of(assignments.findByEmployeeIdOrderByStartDateAscKindAsc(employeeId));
  }

  /** History of the caller's own record, read-only (FR-06): no role is needed. */
  public List<AssignmentResponse> mine() {
    UUID accountId = guard.caller().accountId();
    return tenant.callAs(
        TenantContext.wholeGroup(organization.groupId()),
        () ->
            ownTransaction.execute(status ->
                employees
                    .findByAccountId(accountId)
                    .map(e ->
                        views.of(assignments.findByEmployeeIdOrderByStartDateAscKindAsc(e.getId())))
                    .orElseThrow(() ->
                        new BusinessException(
                            EmployeeErrorCode.PROFILE_NOT_LINKED, "No employee record for you"))));
  }

  /**
   * Opens the history of a new record with its post from the hire date (called on create).
   *
   * @param employee the saved record
   */
  @Transactional
  public void start(Employee employee) {
    assignments.saveAndFlush(
        new Assignment(
            employee, AssignmentKind.PRIMARY, employee.post(), employee.getHireDate(), null));
  }

  /**
   * Keeps the first main post starting on the hire date after the hire date changed.
   *
   * @param employee the record with its new hire date
   */
  @Transactional
  public void followHireDate(Employee employee) {
    List<Assignment> primaries = primaries(employee.getId());
    if (primaries.isEmpty()) {
      start(employee);
      return;
    }
    LocalDate hired = employee.getHireDate();
    if (primaries.size() > 1 && !hired.isBefore(primaries.get(1).getStartDate())) {
      throw new BusinessException(
          EmployeeErrorCode.TRANSFER_DATE, "The hire date must be before the first transfer");
    }
    boolean concurrentBefore =
        assignments
            .findByEmployeeIdAndKindOrderByStartDateAsc(employee.getId(), AssignmentKind.CONCURRENT)
            .stream()
            .anyMatch(a -> a.getStartDate().isBefore(hired));
    if (concurrentBefore) {
      throw new BusinessException(
          EmployeeErrorCode.ASSIGNMENT, "A concurrent post would start before the hire date");
    }
    Assignment first = primaries.getFirst();
    if (!first.getStartDate().equals(hired)) {
      first.startOn(hired);
      record(AuditAction.UPDATE, first, "START_DATE");
    }
  }

  /**
   * Moves an employee to a new post from {@code effectiveDate}; a day up to today applies at once.
   */
  @Transactional
  public AssignmentResponse transfer(UUID employeeId, TransferRequest request) {
    Employee employee = lockedWorking(employeeId);
    Assignment.Post post =
        new Assignment.Post(request.unitId(), request.jobTitle().strip(), request.managerId());
    rules.check(employee, post);
    LocalDate today = WorkDay.today(clock);
    Assignment current = currentPost(employee, today);
    if (!request.effectiveDate().isAfter(current.getStartDate())) {
      throw new BusinessException(
          EmployeeErrorCode.TRANSFER_DATE, "A transfer starts after the current post started");
    }
    if (current.post().equals(post)) {
      throw new BusinessException(EmployeeErrorCode.ASSIGNMENT, "The new post is the same");
    }
    current.endOn(request.effectiveDate().minusDays(1));
    record(AuditAction.UPDATE, current, "END_DATE");
    Assignment saved =
        assignments.saveAndFlush(
            new Assignment(employee, AssignmentKind.PRIMARY, post, request.effectiveDate(), null));
    if (!request.effectiveDate().isAfter(today)) {
      mover.move(employee, saved, actor());
    }
    record(AuditAction.CREATE, saved, saved.getKind().name());
    return views.of(saved);
  }

  /** Adds a concurrent post (recorded only). */
  @Transactional
  public AssignmentResponse addConcurrent(UUID employeeId, ConcurrentPostRequest request) {
    Employee employee = lockedWorking(employeeId);
    Assignment.Post post = new Assignment.Post(request.unitId(), request.jobTitle().strip(), null);
    rules.check(employee, post);
    if (request.startDate().isBefore(employee.getHireDate())) {
      throw new BusinessException(
          EmployeeErrorCode.ASSIGNMENT, "A concurrent post starts on or after the hire date");
    }
    PostRules.checkEnd(request.startDate(), request.endDate());
    Assignment saved =
        assignments.saveAndFlush(
            new Assignment(
                employee, AssignmentKind.CONCURRENT, post, request.startDate(), request.endDate()));
    record(AuditAction.CREATE, saved, saved.getKind().name());
    return views.of(saved);
  }

  /** Sets the last day of a concurrent post. */
  @Transactional
  public AssignmentResponse endConcurrent(UUID id, AssignmentEndRequest request) {
    Assignment row = lockedRow(id);
    if (row.getKind() != AssignmentKind.CONCURRENT) {
      throw new BusinessException(
          EmployeeErrorCode.ASSIGNMENT, "A main post ends with the next transfer");
    }
    StaleEdits.check(request.version(), row.getVersion());
    PostRules.checkEnd(row.getStartDate(), request.endDate());
    row.endOn(request.endDate());
    Assignment saved = assignments.saveAndFlush(row);
    record(AuditAction.UPDATE, saved, "END_DATE");
    return views.of(saved);
  }

  /** Removes a row that has not started: a pending transfer reopens the current post. */
  @Transactional
  public void cancel(UUID id) {
    Assignment row = lockedRow(id);
    LocalDate today = WorkDay.today(clock);
    if (row.status(today) != AssignmentStatus.PENDING) {
      throw new BusinessException(
          EmployeeErrorCode.ASSIGNMENT, "Only a transfer or post that has not started is removed");
    }
    if (row.getKind() == AssignmentKind.PRIMARY) {
      Assignment before =
          previous(row)
              .orElseThrow(() ->
                  new BusinessException(
                      EmployeeErrorCode.ASSIGNMENT,
                      "The first post follows the hire date; change the hire date instead"));
      before.endOn(null);
      record(AuditAction.UPDATE, before, "END_DATE");
    }
    assignments.delete(row);
    assignments.flush();
    record(AuditAction.UPDATE, row, "CANCELLED");
  }

  /**
   * The main post a transfer follows: the last one, unless a transfer is already pending (the first
   * post never counts as one, even before a future hire date). A record without history gets its
   * first post now.
   */
  private Assignment currentPost(Employee employee, LocalDate today) {
    List<Assignment> primaries = primaries(employee.getId());
    if (primaries.isEmpty()) {
      start(employee);
      primaries = primaries(employee.getId());
    }
    boolean pending =
        primaries.stream().skip(1).anyMatch(a -> a.status(today) == AssignmentStatus.PENDING);
    if (pending) {
      throw new BusinessException(
          EmployeeErrorCode.TRANSFER_PENDING, "Cancel the pending transfer first");
    }
    return primaries.getLast();
  }

  /** A row with its employee locked; the caller reaches both the employee and the row's unit. */
  private Assignment lockedRow(UUID id) {
    Assignment row = find(id);
    Employee employee = lockedForChange(row.getEmployeeId());
    guard.check(Action.UPDATE, employee.getCompanyId(), row.getUnitId(), null);
    return row;
  }

  private Optional<Assignment> previous(Assignment row) {
    return primaries(row.getEmployeeId()).stream()
        .filter(a -> a.getStartDate().isBefore(row.getStartDate()))
        .reduce((first, second) -> second);
  }

  private List<Assignment> primaries(UUID employeeId) {
    return assignments.findByEmployeeIdAndKindOrderByStartDateAsc(
        employeeId, AssignmentKind.PRIMARY);
  }

  private Assignment find(UUID id) {
    return assignments
        .findById(id)
        .orElseThrow(() -> new BusinessException(CommonErrorCode.NOT_FOUND, "No such post"));
  }

  private Employee lockedForChange(UUID employeeId) {
    Employee employee =
        employees
            .findLockedById(employeeId)
            .orElseThrow(() -> new BusinessException(CommonErrorCode.NOT_FOUND, "No such record"));
    checkRight(Action.UPDATE, employee);
    return employee;
  }

  /** A new post only for a working employee. */
  private Employee lockedWorking(UUID employeeId) {
    Employee employee = lockedForChange(employeeId);
    if (employee.getStatus() != EmployeeStatus.ACTIVE) {
      throw new BusinessException(
          EmployeeErrorCode.ASSIGNMENT, "Only a working employee gets a new post");
    }
    return employee;
  }

  private void checkRight(Action action, Employee employee) {
    guard.check(action, employee.getCompanyId(), employee.getUnitId(), employee.getAccountId());
  }

  private AuditEntry.Actor actor() {
    CallerAccess caller = guard.caller();
    return new AuditEntry.Actor(caller.accountId(), caller.email());
  }

  private void record(AuditAction action, Assignment row, String field) {
    audit.record(
        new AuditEntry(
            row.getCompanyId(), actor(), action, ENTITY_TYPE, row.getId(), List.of(field)));
  }
}
