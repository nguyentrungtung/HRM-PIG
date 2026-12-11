package vn.hrmpig.identity.internal.service;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.identity.AccountCreated;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.internal.dto.AccountRequest;
import vn.hrmpig.identity.internal.dto.AccountResponse;
import vn.hrmpig.identity.internal.dto.AssignmentDto;
import vn.hrmpig.identity.internal.dto.AssignmentResponse;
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

  /** Wires the repositories, the assignment rules, invitations and events. */
  public AccountService(
      AccountRepository accounts,
      RoleAssignmentRepository assignments,
      RoleAssigner assigner,
      Invitations invitations,
      ApplicationEventPublisher events) {
    this.accounts = accounts;
    this.assignments = assignments;
    this.assigner = assigner;
    this.invitations = invitations;
    this.events = events;
  }

  /**
   * Accounts of the company, by e-mail, each with its role there: the system administrator sees
   * every account, others (USERS:VIEW in the company) the accounts holding a role there.
   */
  @Transactional(readOnly = true)
  public List<AccountResponse> list(UUID companyId) {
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
        .map(a -> toResponse(a, byAccount.get(a.getId()), roleById))
        .toList();
  }

  /** Creates a pending account with its role and sends the activation e-mail (AC4, AC6). */
  @Transactional
  public AccountResponse create(AccountRequest request) {
    String email = request.email().strip();
    if (accounts.existsByEmailIgnoreCase(email)) {
      throw new BusinessException(IdentityErrorCode.EMAIL_EXISTS, "E-mail already used");
    }
    Account account = accounts.saveAndFlush(Account.invited(email));
    RoleAssignment held =
        assigner.assign(account.getId(), List.of(request.assignment()), Action.CREATE).getFirst();
    invitations.send(account);
    events.publishEvent(new AccountCreated(account.getId(), account.getEmail()));
    return toResponse(account, held, assigner.rolesById(List.of(held)));
  }

  /**
   * Gives or replaces the account's one role in the company (BR-02, TASK-057); roles in other
   * companies stay.
   */
  @Transactional
  public AccountResponse setRole(UUID id, UUID companyId, AssignmentDto requested) {
    final Account account = loadManaged(id, Action.UPDATE);
    assigner.checkRoleOf(requested.roleId(), companyId);
    assignments.deleteAll(assignments.findByAccountIdAndCompanyId(id, companyId));
    assignments.flush();
    RoleAssignment held = assigner.assign(id, List.of(requested), Action.UPDATE).getFirst();
    events.publishEvent(new AccessChanged());
    return toResponse(account, held, assigner.rolesById(List.of(held)));
  }

  /** Takes the account out of the company: its role there goes, roles elsewhere stay. */
  @Transactional
  public void removeRole(UUID id, UUID companyId) {
    loadManaged(id, Action.UPDATE);
    RoleGuard.checkManages(companyId, Action.UPDATE);
    assignments.deleteAll(assignments.findByAccountIdAndCompanyId(id, companyId));
    events.publishEvent(new AccessChanged());
  }

  /** Locks the account; its sessions end on their next request (AC5). */
  @Transactional
  public void lock(UUID id) {
    loadManaged(id, Action.UPDATE).disable();
    events.publishEvent(new AccessChanged());
  }

  /** Unlocks the account (back to pending if it was never activated). */
  @Transactional
  public void unlock(UUID id) {
    loadManaged(id, Action.UPDATE).enable();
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

  /**
   * The account, when the caller may change it: visible to the caller and, for someone who is not
   * the system administrator, entirely within their rights (never their own account).
   */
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

  private static AccountResponse toResponse(
      Account account, RoleAssignment held, Map<UUID, Role> roleById) {
    AssignmentResponse role =
        held == null || !roleById.containsKey(held.getRoleId())
            ? null
            : new AssignmentResponse(
                held.getRoleId(),
                roleById.get(held.getRoleId()).getName(),
                held.getCompanyId(),
                held.getUnitId());
    return new AccountResponse(
        account.getId(), account.getEmail(), account.getStatus(), account.isSystemAdmin(), role);
  }
}
