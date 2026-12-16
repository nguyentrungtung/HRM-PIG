package vn.hrmpig.identity;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** What other modules may ask the identity module. */
public interface IdentityFacade {

  /**
   * The account with this login e-mail, compared without case (e-mails are unique system-wide).
   *
   * @param email the e-mail
   * @return the account id, or empty
   */
  Optional<UUID> accountIdByEmail(String email);

  /**
   * The "company HR" approvers (TASK-026 Q3): active accounts whose role in the company grants
   * {@code REQUESTS:APPROVE} with company or group scope.
   *
   * @param companyId the company
   * @return their account ids, maybe empty
   */
  Set<UUID> companyApprovers(UUID companyId);

  /**
   * Active e-mail addresses of company HR / document administrators (accounts with {@code
   * DOCUMENTS:VIEW} at company or group scope, TASK-038).
   *
   * @param companyId the company
   * @return distinct sorted e-mail addresses
   */
  List<String> companyDocumentHrEmails(UUID companyId);

  /**
   * Active e-mail addresses of company HR who manage employee records (accounts with {@code
   * EMPLOYEES:UPDATE} at company or group scope, TASK-021 contract reminders).
   *
   * @param companyId the company
   * @return distinct sorted e-mail addresses
   */
  List<String> companyEmployeeHrEmails(UUID companyId);

  /**
   * Active e-mail addresses of company HR who disburse and settle advances (accounts with {@code
   * ADVANCES:UPDATE} at company or group scope, TASK-061).
   *
   * @param companyId the company
   * @return distinct sorted e-mail addresses
   */
  List<String> companyAdvanceHrEmails(UUID companyId);

  /**
   * E-mail address of an account by id (TASK-061).
   *
   * @param accountId account id
   * @return e-mail address, or empty
   */
  Optional<String> emailByAccountId(UUID accountId);

  /**
   * Active e-mail addresses keyed by account id for bulk notifications (TASK-030).
   *
   * @param accountIds account ids
   * @return map of active account id to e-mail
   */
  Map<UUID, String> emailsByAccountIds(Collection<UUID> accountIds);

  /** Role ids assigned to {@code accountId} inside {@code companyId} (TASK-040). */
  Set<UUID> callerRoleIds(UUID accountId, UUID companyId);

  /** Whether {@code roleId} belongs to {@code companyId} (TASK-040). */
  boolean roleExistsInCompany(UUID companyId, UUID roleId);

  /**
   * Default {@code HR} template role id in {@code companyId}, if present (TASK-072).
   *
   * @param companyId company id
   * @return role id, or empty
   */
  Optional<UUID> companyHrRoleId(UUID companyId);

  /**
   * Roles defined in {@code companyId}, sorted by name (TASK-072).
   *
   * @param companyId company id
   * @return role options
   */
  List<RoleOption> companyRoles(UUID companyId);

  /**
   * Role display names keyed by role id (TASK-072).
   *
   * @param roleIds role ids
   * @return map of role id to role name
   */
  Map<UUID, String> roleNamesByIds(Collection<UUID> roleIds);

  /**
   * Sets the last day the account may be used: its employee's last working day (BR-41, TASK-023).
   * From the next day (Vietnam time) it can no longer sign in, its sessions stop working, and the
   * daily job locks it. Joins the caller's transaction.
   *
   * @param accountId the account
   * @param lastDay last working day, or null to cancel a planned lock
   */
  void scheduleDeactivation(UUID accountId, LocalDate lastDay);

  /**
   * Role summary for cross-module assignee selectors (TASK-072).
   *
   * @param id role id
   * @param name display name
   * @param templateCode optional template code (ADMIN/HR/MANAGER/EMPLOYEE)
   */
  record RoleOption(UUID id, String name, String templateCode) {}
}
