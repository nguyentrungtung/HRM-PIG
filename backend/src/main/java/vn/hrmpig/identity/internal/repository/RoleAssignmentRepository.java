package vn.hrmpig.identity.internal.repository;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.Feature;
import vn.hrmpig.identity.internal.entity.AccountStatus;
import vn.hrmpig.identity.internal.entity.RoleAssignment;
import vn.hrmpig.identity.internal.entity.RoleScope;

/** Role assignments visible to the caller (tenant filters + RLS). */
public interface RoleAssignmentRepository extends JpaRepository<RoleAssignment, UUID> {

  /** E-mails of the accounts holding a role, sorted (AC3). */
  @Query(
      "select distinct a.email from RoleAssignment r, Account a"
          + " where a.id = r.accountId and r.roleId = :roleId order by a.email")
  List<String> findAccountEmailsByRoleId(@Param("roleId") UUID roleId);

  /**
   * Active accounts whose role in the company grants {@code feature:action} with one of the scopes
   * (TASK-026 Q3).
   */
  @Query(
      "select distinct r.accountId from RoleAssignment r, Account a, Role role"
          + " join role.permissions p"
          + " where a.id = r.accountId and role.id = r.roleId and r.companyId = :companyId"
          + " and a.status = :status and role.scope in :scopes"
          + " and p.feature = :feature and p.action = :action")
  Set<UUID> findAccountIdsGranting(
      @Param("companyId") UUID companyId,
      @Param("feature") Feature feature,
      @Param("action") Action action,
      @Param("scopes") Collection<RoleScope> scopes,
      @Param("status") AccountStatus status);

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

  /** True when a system administrator account holds the role (BR-43 role separation). */
  @Query(
      "select count(r) > 0 from RoleAssignment r, Account a"
          + " where a.id = r.accountId and r.roleId = :roleId and a.systemAdmin = true")
  boolean existsSystemAdminHolder(@Param("roleId") UUID roleId);
}
