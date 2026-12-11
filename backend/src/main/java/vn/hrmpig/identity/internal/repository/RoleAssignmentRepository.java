package vn.hrmpig.identity.internal.repository;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.hrmpig.identity.internal.entity.RoleAssignment;

/** Role assignments visible to the caller (tenant filters + RLS). */
public interface RoleAssignmentRepository extends JpaRepository<RoleAssignment, UUID> {

  /** E-mails of the accounts holding a role, sorted (AC3). */
  @Query(
      "select distinct a.email from RoleAssignment r, Account a"
          + " where a.id = r.accountId and r.roleId = :roleId order by a.email")
  List<String> findAccountEmailsByRoleId(@Param("roleId") UUID roleId);

  /** Assignments of an account. */
  List<RoleAssignment> findByAccountId(UUID accountId);

  /** Assignments in a company: at most one per account (BR-02, TASK-057). */
  List<RoleAssignment> findByCompanyId(UUID companyId);

  /** The account's assignment in the company (at most one). */
  List<RoleAssignment> findByAccountIdAndCompanyId(UUID accountId, UUID companyId);

  /** True when the account holds the role (any unit). */
  boolean existsByAccountIdAndRoleId(UUID accountId, UUID roleId);

  /** True when somebody holds the role. */
  boolean existsByRoleId(UUID roleId);
}
