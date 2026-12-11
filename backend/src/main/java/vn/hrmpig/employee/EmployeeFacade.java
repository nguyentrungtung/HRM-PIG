package vn.hrmpig.employee;

import java.util.Optional;
import java.util.UUID;

/** What other modules may ask the employee module; answers respect RLS. */
public interface EmployeeFacade {

  /**
   * Routing facts of one record.
   *
   * @param employeeId record id
   * @return the record's routing facts, or empty when unknown or invisible
   */
  Optional<EmployeeProfile> profile(UUID employeeId);

  /**
   * Routing facts of the record linked to a login account.
   *
   * @param accountId login account
   * @return the record linked to the account, or empty
   */
  Optional<EmployeeProfile> profileByAccount(UUID accountId);
}
