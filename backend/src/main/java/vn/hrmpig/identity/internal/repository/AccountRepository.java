package vn.hrmpig.identity.internal.repository;

import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.hrmpig.identity.internal.entity.Account;
import vn.hrmpig.identity.internal.entity.AccountStatus;

/** Accounts by id and by e-mail (case-insensitive, matches the {@code lower(email)} index). */
public interface AccountRepository extends JpaRepository<Account, UUID> {

  /** E-mail already used (case-insensitive, BR-04). */
  boolean existsByEmailIgnoreCase(String email);

  /** Finds an account by e-mail, ignoring case. */
  Optional<Account> findByEmailIgnoreCase(String email);

  /**
   * The oldest system administrator in {@code status}: demo data is seeded in its name (TASK-050).
   */
  Optional<Account> findFirstBySystemAdminTrueAndStatusOrderByCreatedAtAsc(AccountStatus status);

  /**
   * Same lookup with a row lock ({@code SELECT … FOR UPDATE}): concurrent logins of one account run
   * one after another, so no failure is lost from the lockout counter (SOLUTION §7b).
   */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select a from Account a where lower(a.email) = lower(:email)")
  Optional<Account> findForLogin(@Param("email") String email);

  /** Active accounts whose last day of use is before {@code today} (TASK-023). */
  @Query(
      "select a from Account a where a.status = vn.hrmpig.identity.internal.entity.AccountStatus"
          + ".ACTIVE and a.deactivateAfter < :today")
  List<Account> findDueForDeactivation(@Param("today") LocalDate today);
}
