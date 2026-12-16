package vn.hrmpig.employee.internal.repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.hrmpig.employee.internal.dto.HeadcountRows;
import vn.hrmpig.employee.internal.entity.Assignment;
import vn.hrmpig.employee.internal.entity.AssignmentKind;

/** Work-history rows; RLS limits every query to the caller's companies. */
public interface AssignmentRepository extends JpaRepository<Assignment, UUID> {

  /** History of one employee, oldest first. */
  List<Assignment> findByEmployeeIdOrderByStartDateAscKindAsc(UUID employeeId);

  /** Rows of one kind of an employee, oldest first. */
  List<Assignment> findByEmployeeIdAndKindOrderByStartDateAsc(UUID employeeId, AssignmentKind kind);

  /**
   * Main posts held on {@code today} that the employee record does not show yet: transfers whose
   * day has come.
   */
  @Query(
      "select a from Assignment a, Employee e where e.id = a.employeeId and a.kind ="
          + " vn.hrmpig.employee.internal.entity.AssignmentKind.PRIMARY and a.startDate <= :today"
          + " and (a.endDate is null or a.endDate >= :today) and (e.unitId <> a.unitId"
          + " or e.jobTitle <> a.jobTitle or (e.managerId is null and a.managerId is not null)"
          + " or (e.managerId is not null and a.managerId is null) or e.managerId <> a.managerId)")
  List<Assignment> findDuePrimaries(@Param("today") LocalDate today);

  /** Main posts of a company that cover at least one day of the range (TASK-036 AC41). */
  @Query(
      "select a from Assignment a where a.companyId = :companyId and a.kind ="
          + " vn.hrmpig.employee.internal.entity.AssignmentKind.PRIMARY and a.startDate <= :to"
          + " and (a.endDate is null or a.endDate >= :from) order by a.employeeId, a.startDate")
  List<Assignment> findPrimariesBetween(
      @Param("companyId") UUID companyId, @Param("from") LocalDate from, @Param("to") LocalDate to);

  /** Employees with any work-history row at {@code unitId}: the unit cannot be deleted. */
  @Query("select count(distinct a.employeeId) from Assignment a where a.unitId = :unitId")
  long countEmployeesWithHistoryAt(@Param("unitId") UUID unitId);

  /** Minimal primary assignment rows across companies for period-end unit lookup. */
  @Query(
      "select new vn.hrmpig.employee.internal.dto.HeadcountRows$AssignmentRow("
          + "a.companyId, a.employeeId, a.unitId, a.startDate, a.endDate)"
          + " from Assignment a where a.companyId in :companyIds and a.kind ="
          + " vn.hrmpig.employee.internal.entity.AssignmentKind.PRIMARY")
  List<HeadcountRows.AssignmentRow> findPrimaryRows(
      @Param("companyIds") Collection<UUID> companyIds);

  /** Active concurrent posts for {@code employeeIds} on {@code today} (TASK-042). */
  @Query(
      "select a from Assignment a where a.employeeId in :employeeIds"
          + " and a.kind = vn.hrmpig.employee.internal.entity.AssignmentKind.CONCURRENT"
          + " and a.startDate <= :today"
          + " and (a.endDate is null or a.endDate >= :today)"
          + " order by a.startDate asc, a.id asc")
  List<Assignment> findActiveConcurrentByEmployeeIds(
      @Param("employeeIds") Collection<UUID> employeeIds, @Param("today") LocalDate today);
}
