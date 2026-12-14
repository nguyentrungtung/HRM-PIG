package vn.hrmpig.employee.internal.service.contract;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import vn.hrmpig.audit.AuditAction;
import vn.hrmpig.audit.AuditEntry;
import vn.hrmpig.audit.AuditFacade;
import vn.hrmpig.document.DocumentFacade;
import vn.hrmpig.employee.internal.dto.ContractRequest;
import vn.hrmpig.employee.internal.dto.ContractResponse;
import vn.hrmpig.employee.internal.dto.TerminationRequest;
import vn.hrmpig.employee.internal.entity.Employee;
import vn.hrmpig.employee.internal.entity.EmploymentContract;
import vn.hrmpig.employee.internal.repository.ContractRepository;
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
import vn.hrmpig.shared.text.HtmlSanitizer;

/**
 * Labour contracts of an employee (US-07, BR-06). Viewing needs EMPLOYEES:VIEW on the record,
 * changes EMPLOYEES:UPDATE; changes of one employee run under a lock on the record so two
 * overlapping contracts are never both accepted.
 */
@Service
@SuppressWarnings("PMD.ExcessiveImports")
public class ContractService {

  static final String ENTITY_TYPE = "CONTRACT";

  private final ContractRepository contracts;
  private final EmployeeRepository employees;
  private final EmployeeGuard guard;
  private final DocumentFacade documents;
  private final AuditFacade audit;
  private final OrganizationFacade organization;
  private final CurrentTenant tenant;
  private final TransactionTemplate ownTransaction;
  private final Clock clock;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  ContractService(
      ContractRepository contracts,
      EmployeeRepository employees,
      EmployeeGuard guard,
      DocumentFacade documents,
      AuditFacade audit,
      OrganizationFacade organization,
      CurrentTenant tenant,
      PlatformTransactionManager transactionManager,
      Clock clock) {
    this.contracts = contracts;
    this.employees = employees;
    this.guard = guard;
    this.documents = documents;
    this.audit = audit;
    this.organization = organization;
    this.tenant = tenant;
    // own transaction: the group-wide tenant context applies when the connection is taken
    this.ownTransaction = new TransactionTemplate(transactionManager);
    this.ownTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    this.clock = clock;
  }

  /** Contracts of a visible employee, oldest first. */
  @Transactional(readOnly = true)
  public List<ContractResponse> list(UUID employeeId) {
    Employee employee =
        employees
            .findById(employeeId)
            .orElseThrow(() -> new BusinessException(CommonErrorCode.NOT_FOUND, "No such record"));
    checkRight(Action.VIEW, employee);
    LocalDate today = LocalDate.now(clock);
    return contracts.findByEmployeeIdOrderByStartDateAsc(employeeId).stream()
        .map(c -> toResponse(c, today))
        .toList();
  }

  /**
   * Contracts of the caller's own record, read-only (FR-06, BR-21): no role is needed in its
   * company, like "my profile".
   */
  public List<ContractResponse> mine() {
    UUID accountId = guard.caller().accountId();
    LocalDate today = LocalDate.now(clock);
    return tenant.callAs(
        TenantContext.wholeGroup(organization.groupId()),
        () ->
            ownTransaction.execute(status ->
                employees
                    .findByAccountId(accountId)
                    .map(e ->
                        contracts.findByEmployeeIdOrderByStartDateAsc(e.getId()).stream()
                            .map(c -> toResponse(c, today))
                            .toList())
                    .orElseThrow(() ->
                        new BusinessException(
                            EmployeeErrorCode.PROFILE_NOT_LINKED, "No employee record for you"))));
  }

  /** Adds a contract to an employee. */
  @Transactional
  public ContractResponse add(UUID employeeId, ContractRequest request) {
    Employee employee = lockedForChange(employeeId);
    checkScan(request, employeeId);
    if (contracts.existsByCompanyIdAndNumberIgnoreCase(
        employee.getCompanyId(), request.number().strip())) {
      throw numberExists();
    }
    checkOverlap(employeeId, null, request.startDate(), request.endDate());
    EmploymentContract contract =
        new EmploymentContract(employee.getGroupId(), employee.getCompanyId(), employeeId);
    Set<EmploymentContract.Field> fields =
        contract.apply(
            request.number(),
            request.type(),
            request.startDate(),
            request.endDate(),
            request.scanDocumentId(),
            HtmlSanitizer.clean(request.note()));
    EmploymentContract saved = save(contract);
    record(AuditAction.CREATE, saved, fields);
    return toResponse(saved, LocalDate.now(clock));
  }

  /** Changes a running contract; a changed end date opens a new expiry reminder. */
  @Transactional
  public ContractResponse update(UUID id, ContractRequest request) {
    EmploymentContract contract = find(id);
    lockedForChange(contract.getEmployeeId());
    if (contract.getTerminatedOn() != null) {
      throw new BusinessException(
          EmployeeErrorCode.CONTRACT_TERMINATION, "A terminated contract cannot change");
    }
    StaleEdits.check(request.version(), contract.getVersion());
    checkScan(request, contract.getEmployeeId());
    if (!contract.getNumber().equalsIgnoreCase(request.number().strip())
        && contracts.existsByCompanyIdAndNumberIgnoreCase(
            contract.getCompanyId(), request.number().strip())) {
      throw numberExists();
    }
    checkOverlap(contract.getEmployeeId(), id, request.startDate(), request.endDate());
    Set<EmploymentContract.Field> fields =
        contract.apply(
            request.number(),
            request.type(),
            request.startDate(),
            request.endDate(),
            request.scanDocumentId(),
            HtmlSanitizer.clean(request.note()));
    EmploymentContract saved = save(contract);
    record(AuditAction.UPDATE, saved, fields);
    return toResponse(saved, LocalDate.now(clock));
  }

  /** Ends a contract early, on a day inside it. */
  @Transactional
  public ContractResponse terminate(UUID id, TerminationRequest request) {
    EmploymentContract contract = find(id);
    lockedForChange(contract.getEmployeeId());
    StaleEdits.check(request.version(), contract.getVersion());
    LocalDate day = request.terminatedOn();
    boolean inside =
        !day.isBefore(contract.getStartDate())
            && (contract.getEndDate() == null || !day.isAfter(contract.getEndDate()));
    if (contract.getTerminatedOn() != null || !inside) {
      throw new BusinessException(
          EmployeeErrorCode.CONTRACT_TERMINATION,
          "Only a running contract ends early, on a day inside it");
    }
    contract.terminate(day, request.reason());
    EmploymentContract saved = save(contract);
    record(AuditAction.UPDATE, saved, List.of(EmploymentContract.Field.TERMINATION));
    return toResponse(saved, LocalDate.now(clock));
  }

  /** Maps a contract with its status on {@code today}. */
  static ContractResponse toResponse(EmploymentContract c, LocalDate today) {
    return new ContractResponse(
        c.getId(),
        c.getCompanyId(),
        c.getEmployeeId(),
        c.getNumber(),
        c.getType(),
        c.getStartDate(),
        c.getEndDate(),
        c.getScanDocumentId(),
        c.getNote(),
        c.getTerminatedOn(),
        c.getTerminationReason(),
        ContractRules.status(c.getEndDate(), c.getTerminatedOn(), today),
        c.getVersion());
  }

  private EmploymentContract find(UUID id) {
    return contracts
        .findById(id)
        .orElseThrow(() -> new BusinessException(CommonErrorCode.NOT_FOUND, "No such contract"));
  }

  private Employee lockedForChange(UUID employeeId) {
    Employee employee =
        employees
            .findLockedById(employeeId)
            .orElseThrow(() -> new BusinessException(CommonErrorCode.NOT_FOUND, "No such record"));
    checkRight(Action.UPDATE, employee);
    return employee;
  }

  private void checkRight(Action action, Employee employee) {
    guard.check(action, employee.getCompanyId(), employee.getUnitId(), employee.getAccountId());
  }

  private void checkScan(ContractRequest request, UUID employeeId) {
    if (request.scanDocumentId() != null
        && !documents.belongsTo(request.scanDocumentId(), employeeId)) {
      throw new BusinessException(
          EmployeeErrorCode.CONTRACT_SCAN, "The scan must be a document of this employee");
    }
  }

  private void checkOverlap(UUID employeeId, UUID selfId, LocalDate start, LocalDate end) {
    boolean overlaps =
        contracts.findByEmployeeIdOrderByStartDateAsc(employeeId).stream()
            .filter(c -> !c.getId().equals(selfId))
            .anyMatch(c ->
                ContractRules.overlaps(
                    c.getStartDate(),
                    ContractRules.lastDay(c.getEndDate(), c.getTerminatedOn()),
                    start,
                    end));
    if (overlaps) {
      throw new BusinessException(
          EmployeeErrorCode.CONTRACT_OVERLAP,
          "Another contract of the employee is in force on some of these days");
    }
  }

  private EmploymentContract save(EmploymentContract contract) {
    try {
      return contracts.saveAndFlush(contract);
    } catch (DataIntegrityViolationException e) {
      if (String.valueOf(e.getMostSpecificCause().getMessage())
          .contains("uq_emp_contract_number")) {
        throw numberExists();
      }
      throw e;
    }
  }

  private static BusinessException numberExists() {
    return new BusinessException(
        EmployeeErrorCode.CONTRACT_NUMBER_EXISTS, "Another contract has this number");
  }

  private void record(
      AuditAction action, EmploymentContract contract, Collection<EmploymentContract.Field> f) {
    if (action == AuditAction.UPDATE && f.isEmpty()) {
      return;
    }
    CallerAccess caller = guard.caller();
    audit.record(
        new AuditEntry(
            contract.getCompanyId(),
            new AuditEntry.Actor(caller.accountId(), caller.email()),
            action,
            ENTITY_TYPE,
            contract.getId(),
            f.stream().sorted().map(Enum::name).toList()));
  }
}
