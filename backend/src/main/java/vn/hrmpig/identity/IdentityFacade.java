package vn.hrmpig.identity;

import java.util.List;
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

  /** Role ids assigned to {@code accountId} inside {@code companyId} (TASK-040). */
  Set<UUID> callerRoleIds(UUID accountId, UUID companyId);

  /** Whether {@code roleId} belongs to {@code companyId} (TASK-040). */
  boolean roleExistsInCompany(UUID companyId, UUID roleId);
}
