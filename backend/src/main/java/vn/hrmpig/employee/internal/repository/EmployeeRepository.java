package vn.hrmpig.employee.internal.repository;

import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.hrmpig.employee.EmployeeStatus;
import vn.hrmpig.employee.internal.dto.HeadcountRows;
import vn.hrmpig.employee.internal.entity.Employee;

/** Employee records; RLS limits every query to the caller's companies. */
public interface EmployeeRepository
    extends JpaRepository<Employee, UUID>, JpaSpecificationExecutor<Employee> {

  /**
   * The record, locked until the transaction ends: serialises contract changes of one employee so
   * two overlapping contracts are never both accepted (BR-06).
   */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select e from Employee e where e.id = :id")
  Optional<Employee> findLockedById(@Param("id") UUID id);

  /** Working employees whose last working day is before {@code today} (TASK-023). */
  @Query(
      "select e from Employee e where e.status = vn.hrmpig.employee.EmployeeStatus.ACTIVE"
          + " and e.leavingOn < :today")
  List<Employee> findLeftBefore(@Param("today") LocalDate today);

  /**
   * Terminated employees of {@code companyId} whose last working day is strictly before {@code
   * cutoff} and have not yet been pseudonymized (US-52, TASK-073).
   */
  @Query(
      "select e from Employee e where e.companyId = :companyId"
          + " and e.status = vn.hrmpig.employee.EmployeeStatus.TERMINATED"
          + " and e.leavingOn is not null and e.leavingOn < :cutoff"
          + " and e.pseudonymizedAt is null order by e.id")
  List<Employee> findDueForPseudonymization(
      @Param("companyId") UUID companyId, @Param("cutoff") LocalDate cutoff);

  /**
   * National-id blind indexes among {@code hashes} already held by a working employee (BR-04).
   * Called with the group-wide tenant context: the rule spans companies.
   */
  @Query(
      "select e.nationalIdHash from Employee e where e.status = vn.hrmpig.employee.EmployeeStatus"
          + ".ACTIVE and e.nationalIdHash in :hashes")
  java.util.List<String> findTakenNationalIdHashes(
      @Param("hashes") java.util.Collection<String> hashes);

  /** Lower-case e-mails among {@code emails} already used in the group (group-wide context). */
  @Query("select lower(e.email) from Employee e where lower(e.email) in :emails")
  java.util.List<String> findTakenEmails(@Param("emails") java.util.Collection<String> emails);

  /** Lower-case attendance codes among {@code codes} already used in the company. */
  @Query(
      "select lower(e.attendanceCode) from Employee e where e.companyId = :companyId and"
          + " lower(e.attendanceCode) in :codes")
  java.util.List<String> findTakenAttendanceCodes(
      @Param("companyId") UUID companyId, @Param("codes") java.util.Collection<String> codes);

  /** Every employee of a company, any state (TASK-036 imports). */
  List<Employee> findByCompanyId(UUID companyId);

  /** The record linked to a login account. */
  Optional<Employee> findByAccountId(UUID accountId);

  /** The record with this e-mail, compared without case. */
  Optional<Employee> findByEmailIgnoreCase(String email);

  /** Employees of a unit in a given state (not its sub-units). */
  long countByUnitIdAndStatus(UUID unitId, EmployeeStatus status);

  /** Active primary employees per unit who have started work by {@code onDate} (TASK-042). */
  @Query(
      "select e.unitId as unitId, count(e.id) as employeeCount from Employee e"
          + " where e.unitId in :unitIds"
          + " and e.status = vn.hrmpig.employee.EmployeeStatus.ACTIVE"
          + " and e.hireDate <= :onDate group by e.unitId")
  List<UnitCount> countActivePrimaryByUnits(
      @Param("unitIds") Collection<UUID> unitIds, @Param("onDate") LocalDate onDate);

  /** Active employees with {@code hireDate <= onDate} matching {@code ids} (TASK-042). */
  @Query(
      "select e.id as id, e.fullName as fullName from Employee e"
          + " where e.id in :ids and e.status = vn.hrmpig.employee.EmployeeStatus.ACTIVE"
          + " and e.hireDate <= :onDate")
  List<IdName> findActiveNamesByIdsOnDate(
      @Param("ids") Collection<UUID> ids, @Param("onDate") LocalDate onDate);

  /** Projection for unit headcount aggregation. */
  interface UnitCount {
    UUID getUnitId();

    long getEmployeeCount();
  }

  /** Projection for active employee id-to-name lookup. */
  interface IdName {
    UUID getId();

    String getFullName();
  }

  /** Employees of a company in a given state, ordered by code. */
  java.util.List<Employee> findByCompanyIdAndStatusOrderByCodeAsc(
      UUID companyId, EmployeeStatus status);

  /**
   * Non-PII projection of employees who work at least one day of {@code from}..{@code to}: avoids
   * decrypting encrypted PII columns on 5,000-employee payroll/timesheet runs (TASK-036, TASK-079).
   */
  @Query(
      "select new vn.hrmpig.employee.internal.dto.HeadcountRows$EmployeeSpanRow("
          + "e.id, e.unitId, e.accountId, e.code, e.fullName, e.gender, e.hireDate, e.leavingOn)"
          + " from Employee e where e.companyId = :companyId and e.hireDate <= :to"
          + " and ((e.leavingOn is null and e.status = vn.hrmpig.employee.EmployeeStatus.ACTIVE)"
          + " or e.leavingOn >= :from) order by e.code")
  List<HeadcountRows.EmployeeSpanRow> findEmployedBetween(
      @Param("companyId") UUID companyId, @Param("from") LocalDate from, @Param("to") LocalDate to);

  /**
   * Takes the next employee number of a company (BR-04). The upsert locks the counter row until the
   * transaction ends, so two concurrent creations never get the same number.
   */
  @Query(
      value =
          "insert into emp_code_counter (company_id, group_id, last_value) values (:companyId,"
              + " :groupId, 1) on conflict (company_id) do update set last_value ="
              + " emp_code_counter.last_value + 1 returning last_value",
      nativeQuery = true)
  long nextNumber(@Param("companyId") UUID companyId, @Param("groupId") UUID groupId);

  /** Minimal employee rows across companies for headcount reporting without decrypting PII. */
  @Query(
      "select new vn.hrmpig.employee.internal.dto.HeadcountRows$EmployeeRow("
          + "e.companyId, e.id, e.unitId, e.accountId, e.hireDate, e.leavingOn)"
          + " from Employee e where e.companyId in :companyIds")
  List<HeadcountRows.EmployeeRow> findHeadcountRows(
      @Param("companyIds") Collection<UUID> companyIds);

  /** Minimal non-PII employee rows across companies for HR dashboard aggregation (US-48). */
  @Query(
      "select new vn.hrmpig.employee.internal.dto.HeadcountRows$DashboardEmployeeRow("
          + "e.companyId, e.id, e.unitId, e.accountId, e.code, e.fullName, e.gender,"
          + " e.dateOfBirth, e.hireDate, e.leavingOn, e.status)"
          + " from Employee e where e.companyId in :companyIds")
  List<HeadcountRows.DashboardEmployeeRow> findDashboardRows(
      @Param("companyIds") Collection<UUID> companyIds);
}
