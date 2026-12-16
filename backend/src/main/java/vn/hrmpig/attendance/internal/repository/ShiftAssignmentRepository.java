package vn.hrmpig.attendance.internal.repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.hrmpig.attendance.internal.entity.ShiftAssignment;

/** Shift assignments of visible companies (RLS filtered). */
public interface ShiftAssignmentRepository extends JpaRepository<ShiftAssignment, UUID> {

  /** Whether any assignment references {@code shiftId}. */
  boolean existsByShiftId(UUID shiftId);

  /** Paginated assignments of a company, newest start date first. */
  Page<ShiftAssignment> findByCompanyIdOrderByFromDateDescCreatedAtDesc(
      UUID companyId, Pageable pageable);

  /** Checks overlapping date range for the same employee, excluding {@code exceptId}. */
  @Query(
      "select count(a) > 0 from ShiftAssignment a where a.companyId = :companyId"
          + " and a.employeeId = :employeeId and a.id <> :exceptId"
          + " and a.fromDate <= :toDate"
          + " and (a.toDate is null or a.toDate >= :fromDate)")
  boolean existsOverlappingForEmployee(
      @Param("companyId") UUID companyId,
      @Param("employeeId") UUID employeeId,
      @Param("fromDate") LocalDate fromDate,
      @Param("toDate") LocalDate toDate,
      @Param("exceptId") UUID exceptId);

  /** Checks overlapping date range for the same unit, excluding {@code exceptId}. */
  @Query(
      "select count(a) > 0 from ShiftAssignment a where a.companyId = :companyId"
          + " and a.unitId = :unitId and a.id <> :exceptId"
          + " and a.fromDate <= :toDate"
          + " and (a.toDate is null or a.toDate >= :fromDate)")
  boolean existsOverlappingForUnit(
      @Param("companyId") UUID companyId,
      @Param("unitId") UUID unitId,
      @Param("fromDate") LocalDate fromDate,
      @Param("toDate") LocalDate toDate,
      @Param("exceptId") UUID exceptId);

  /** Assignments relevant to an employee or their unit ancestry on a date range. */
  @Query(
      "select a from ShiftAssignment a where a.companyId = :companyId"
          + " and (a.employeeId = :employeeId or a.unitId in :unitIds)"
          + " and a.fromDate <= :toDate"
          + " and (a.toDate is null or a.toDate >= :fromDate)")
  List<ShiftAssignment> findActiveForEmployeeOrUnits(
      @Param("companyId") UUID companyId,
      @Param("employeeId") UUID employeeId,
      @Param("unitIds") Collection<UUID> unitIds,
      @Param("fromDate") LocalDate fromDate,
      @Param("toDate") LocalDate toDate);

  /** Every assignment of a company that covers at least one day of the range (TASK-036). */
  @Query(
      "select a from ShiftAssignment a where a.companyId = :companyId"
          + " and a.fromDate <= :toDate"
          + " and (a.toDate is null or a.toDate >= :fromDate)")
  List<ShiftAssignment> findActiveInCompany(
      @Param("companyId") UUID companyId,
      @Param("fromDate") LocalDate fromDate,
      @Param("toDate") LocalDate toDate);
}
