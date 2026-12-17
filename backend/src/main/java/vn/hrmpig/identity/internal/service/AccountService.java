package vn.hrmpig.identity.internal.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.audit.AuditAction;
import vn.hrmpig.audit.AuditFacade;
import vn.hrmpig.identity.AccountCreated;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.EmployeeLeavingLookup;
import vn.hrmpig.identity.internal.dto.AccountRequest;
import vn.hrmpig.identity.internal.dto.AccountResponse;
import vn.hrmpig.identity.internal.dto.AssignmentDto;
import vn.hrmpig.identity.internal.dto.AssignmentResponse;
import vn.hrmpig.identity.internal.dto.CompanyAccountRequest;
import vn.hrmpig.identity.internal.dto.CompanyAccountResponse;
import vn.hrmpig.identity.internal.entity.Account;
import vn.hrmpig.identity.internal.entity.AccountStatus;
import vn.hrmpig.identity.internal.entity.Role;
import vn.hrmpig.identity.internal.entity.RoleAssignment;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.identity.internal.repository.RoleAssignmentRepository;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;

/**
 * Accounts and their roles (US-09). Someone who is not the system administrator manages only
 * accounts holding a role in a company they see, and only roles they could grant (AC7).
 */
@Service
public class AccountService {

  private final AccountRepository accounts;
  private final RoleAssignmentRepository assignments;
  private final RoleAssigner assigner;
  private final Invitations invitations;
  private final ApplicationEventPublisher events;
  private final AccountSessions sessions;
  private final AuditFacade audit;
  private final ObjectProvider<EmployeeLeavingLookup> leavingLookup;
  private final Clock clock;

  /**
   * Wires the repositories, the assignment rules, invitations, events, sessions, audit log,
   * employee leaving lookup and clock.
   */
  @SuppressWarnings("PMD.ExcessiveParameterList")
  public AccountService(
      AccountRepository accounts,
      RoleAssignmentRepository assignments,
      RoleAssigner assigner,
      Invitations invitations,
      ApplicationEventPublisher events,
      AccountSessions sessions,
      AuditFacade audit,
      ObjectProvider<EmployeeLeavingLookup> leavingLookup,
      Clock clock) {
    this.accounts = accounts;
    this.assignments = assignments;
    this.assigner = assigner;
    this.invitations = invitations;
    this.events = events;
    this.sessions = sessions;
    this.audit = audit;
    this.leavingLookup = leavingLookup;
    this.clock = clock;
  }

  /**
   * Accounts of the company, by e-mail, each with its one role there: the system administrator sees
   * every account, others (USERS:VIEW in the company) the accounts holding a role there.
   */
  @Transactional(readOnly = true)
  public List<CompanyAccountResponse> listByCompany(UUID companyId) {
    RoleGuard.checkManages(companyId, Action.VIEW);
    Map<UUID, RoleAssignment> byAccount =
        assignments.findByCompanyId(companyId).stream()
            .collect(Collectors.toMap(RoleAssignment::getAccountId, Function.identity()));
    List<Account> listed =
        RoleGuard.callerIsSystemAdmin()
            ? accounts.findAll()
            : accounts.findAllById(byAccount.keySet());
    Map<UUID, Role> roleById = assigner.rolesById(List.copyOf(byAccount.values()));
    return listed.stream()
        .sorted(Comparator.comparing(Account::getEmail))
        .map(a -> toCompanyResponse(a, byAccount.get(a.getId()), roleById))
        .toList();
  }

  /** Creates a pending account in the company with its one role and sends the activation e-mail. */
  @Transactional
  public CompanyAccountResponse createInCompany(UUID companyId, CompanyAccountRequest request) {
    assigner.checkRoleOf(request.roleId(), companyId);
    Account account = inviteAccount(request.email());
    RoleAssignment held =
        assigner.assign(account.getId(), List.of(request.assignment()), Action.CREATE).getFirst();
    finishInvite(account);
    return toCompanyResponse(account, held, assigner.rolesById(List.of(held)));
  }

  /**
   * Gives or replaces the account's one role in the company (BR-02, TASK-057); roles in other
   * companies stay.
   */
  @Transactional
  public CompanyAccountResponse setRole(UUID id, UUID companyId, AssignmentDto requested) {
    final Account account = loadManaged(id, Action.UPDATE);
    assigner.checkRoleOf(requested.roleId(), companyId);
    assignments.deleteAll(assignments.findByAccountIdAndCompanyId(id, companyId));
    assignments.flush();
    RoleAssignment held = assigner.assign(id, List.of(requested), Action.UPDATE).getFirst();
    events.publishEvent(new AccessChanged());
    return toCompanyResponse(account, held, assigner.rolesById(List.of(held)));
  }

  /** Takes the account out of the company: its role there goes, roles elsewhere stay. */
  @Transactional
  public void removeRole(UUID id, UUID companyId) {
    loadManaged(id, Action.UPDATE);
    RoleGuard.checkManages(companyId, Action.UPDATE);
    List<RoleAssignment> removed = assignments.findByAccountIdAndCompanyId(id, companyId);
    assignments.deleteAll(removed);
    if (!removed.isEmpty()) {
      IdentityAudit.recordAccount(audit, companyId, AuditAction.DELETE, id, List.of("roleId"));
    }
    events.publishEvent(new AccessChanged());
  }

  /** Deprecated group-wide list (sunset 2027-03-31): use {@link #listByCompany(UUID)}. */
  @Transactional(readOnly = true)
  public List<AccountResponse> list() {
    Map<UUID, List<RoleAssignment>> byAccount =
        assignments.findAll().stream()
            .filter(a -> RoleGuard.canManage(a.getCompanyId(), Action.VIEW))
            .collect(Collectors.groupingBy(RoleAssignment::getAccountId));
    List<Account> listed =
        RoleGuard.callerIsSystemAdmin()
            ? accounts.findAll()
            : accounts.findAllById(byAccount.keySet());
    Map<UUID, Role> roleById =
        assigner.rolesById(byAccount.values().stream().flatMap(List::stream).toList());
    return listed.stream()
        .sorted(Comparator.comparing(Account::getEmail))
        .map(a -> toLegacyResponse(a, byAccount.getOrDefault(a.getId(), List.of()), roleById))
        .toList();
  }

  /**
   * Deprecated create (sunset 2027-03-31): use {@link #createInCompany(UUID,
   * CompanyAccountRequest)}.
   */
  @Transactional
  public AccountResponse create(AccountRequest request) {
    Account account = inviteAccount(request.email());
    List<RoleAssignment> held =
        assigner.assign(account.getId(), request.assignments(), Action.CREATE);
    finishInvite(account);
    return toLegacyResponse(account, held, assigner.rolesById(held));
  }

  /** Deprecated replace (sunset 2027-03-31): use {@link #setRole(UUID, UUID, AssignmentDto)}. */
  @Transactional
  public AccountResponse replaceAssignments(UUID id, List<AssignmentDto> requested) {
    final Account account = loadManaged(id, Action.UPDATE);
    assignments.deleteAll(assignments.findByAccountId(id));
    assignments.flush();
    List<RoleAssignment> held = assigner.assign(id, requested, Action.UPDATE);
    events.publishEvent(new AccessChanged());
    return toLegacyResponse(account, held, assigner.rolesById(held));
  }

  /** Locks the account and ends all its active sessions immediately (AC5, ADR-0004). */
  @Transactional
  public void lock(UUID id) {
    loadManaged(id, Action.UPDATE).disable();
    sessions.endAll(id);
    IdentityAudit.recordAccount(
        audit,
        IdentityAudit.singleCompanyOrNull(assignments.findByAccountId(id)),
        AuditAction.UPDATE,
        id,
        List.of("status"));
    events.publishEvent(new AccessChanged());
  }

  /** Ends every session of the account (US-49 AC5); same right as locking it. */
  @Transactional
  public void revokeSessions(UUID id) {
    loadManaged(id, Action.UPDATE);
    sessions.endAll(id);
    IdentityAudit.recordAccount(
        audit,
        IdentityAudit.singleCompanyOrNull(assignments.findByAccountId(id)),
        AuditAction.DELETE,
        id,
        List.of("sessions"));
  }

  /** Unlocks the account (back to pending if it was never activated). */
  @Transactional
  public void unlock(UUID id) {
    loadManaged(id, Action.UPDATE).enable();
    IdentityAudit.recordAccount(
        audit,
        IdentityAudit.singleCompanyOrNull(assignments.findByAccountId(id)),
        AuditAction.UPDATE,
        id,
        List.of("status"));
    events.publishEvent(new AccessChanged());
  }

  /** Sends a new activation e-mail; earlier links stop working. */
  @Transactional
  public void resendInvitation(UUID id) {
    Account account = loadManaged(id, Action.UPDATE);
    if (account.getStatus() != AccountStatus.PENDING) {
      throw new BusinessException(CommonErrorCode.CONFLICT, "The account is already activated");
    }
    invitations.send(account);
  }

  private Account inviteAccount(String rawEmail) {
    String email = rawEmail.strip();
    if (accounts.existsByEmailIgnoreCase(email)) {
      throw new BusinessException(IdentityErrorCode.EMAIL_EXISTS, "E-mail already used");
    }
    EmployeeLeavingLookup lookup = leavingLookup.getIfAvailable();
    Optional<EmployeeLeavingLookup.LeavingState> leaving =
        lookup == null ? Optional.empty() : lookup.findByEmail(email);
    LocalDate today = Dates.today(clock);
    if (leaving.isPresent() && leaving.get().hasLeft(today)) {
      throw new BusinessException(
          IdentityErrorCode.EMPLOYEE_LEFT, "The employee with this e-mail has already left");
    }
    Account account = Account.invited(email);
    leaving
        .map(EmployeeLeavingLookup.LeavingState::leavingOn)
        .ifPresent(account::scheduleDeactivation);
    return accounts.saveAndFlush(account);
  }

  private void finishInvite(Account account) {
    invitations.send(account);
    events.publishEvent(new AccountCreated(account.getId(), account.getEmail()));
  }

  private Account loadManaged(UUID id, Action action) {
    boolean admin = RoleGuard.callerIsSystemAdmin();
    Account account =
        accounts
            .findById(id)
            .filter(a -> admin || !assignments.findByAccountId(id).isEmpty())
            .orElseThrow(
                () -> new BusinessException(CommonErrorCode.NOT_FOUND, "Account not found"));
    if (account.isSystemAdmin() && !admin) {
      throw new BusinessException(
          IdentityErrorCode.PRIVILEGE_ESCALATION,
          "Only the system administrator manages this account");
    }
    assigner.checkCovers(id, action);
    return account;
  }

  private static AssignmentResponse toAssignment(RoleAssignment held, Map<UUID, Role> roleById) {
    return held == null || !roleById.containsKey(held.getRoleId())
        ? null
        : new AssignmentResponse(
            held.getRoleId(),
            roleById.get(held.getRoleId()).getName(),
            held.getCompanyId(),
            held.getUnitId());
  }

  private static CompanyAccountResponse toCompanyResponse(
      Account account, RoleAssignment held, Map<UUID, Role> roleById) {
    return new CompanyAccountResponse(
        account.getId(),
        account.getEmail(),
        account.getStatus(),
        account.isSystemAdmin(),
        toAssignment(held, roleById),
        account.getDisabledReason(),
        account.getDeactivateAfter());
  }

  private static AccountResponse toLegacyResponse(
      Account account, List<RoleAssignment> held, Map<UUID, Role> roleById) {
    List<AssignmentResponse> items =
        held.stream()
            .map(a -> toAssignment(a, roleById))
            .filter(a -> a != null)
            .sorted(Comparator.comparing(AssignmentResponse::roleName))
            .toList();
    return new AccountResponse(
        account.getId(), account.getEmail(), account.getStatus(), account.isSystemAdmin(), items);
  }
}
