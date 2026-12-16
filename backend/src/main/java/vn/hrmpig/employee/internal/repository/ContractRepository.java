package vn.hrmpig.employee.internal.repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.hrmpig.employee.internal.dto.HeadcountRows;
import vn.hrmpig.employee.internal.entity.EmploymentContract;

/** Labour contracts; RLS limits every query to the caller's companies. */
public interface ContractRepository extends JpaRepository<EmploymentContract, UUID> {

  /** Contracts of one employee, oldest first. */
  List<EmploymentContract> findByEmployeeIdOrderByStartDateAsc(UUID employeeId);

  /** Every contract of a company (TASK-036 imports). */
  List<EmploymentContract> findByCompanyId(UUID companyId);

  /** Whether the company already has a contract with this number (case-insensitive). */
  boolean existsByCompanyIdAndNumberIgnoreCase(UUID companyId, String number);

  /** Running contracts whose end date lies in {@code [from, to]}, soonest first. */
  @Query(
      "select c from EmploymentContract c where c.terminatedOn is null and c.endDate between"
          + " :from and :to order by c.endDate asc")
  List<EmploymentContract> findEndingBetween(
      @Param("from") LocalDate from, @Param("to") LocalDate to);

  /** Running contracts of a company whose end date lies in {@code [from, to]}, soonest first. */
  @Query(
      "select c from EmploymentContract c where c.companyId = :companyId and c.terminatedOn is"
          + " null and c.endDate between :from and :to order by c.endDate asc")
  List<EmploymentContract> findEndingBetween(
      @Param("companyId") UUID companyId, @Param("from") LocalDate from, @Param("to") LocalDate to);

  /** Running contracts across companies ending in {@code [from, to]}, soonest first. */
  @Query(
      "select c from EmploymentContract c where c.companyId in :companyIds and c.terminatedOn is"
          + " null and c.endDate between :from and :to order by c.endDate asc, c.id asc")
  List<EmploymentContract> findEndingBetween(
      @Param("companyIds") Collection<UUID> companyIds,
      @Param("from") LocalDate from,
      @Param("to") LocalDate to);

  /** Minimal contract rows across companies for headcount reporting. */
  @Query(
      "select new vn.hrmpig.employee.internal.dto.HeadcountRows$ContractRow("
          + "c.companyId, c.employeeId, c.type, c.startDate, c.endDate, c.terminatedOn)"
          + " from EmploymentContract c where c.companyId in :companyIds")
  List<HeadcountRows.ContractRow> findContractRows(
      @Param("companyIds") Collection<UUID> companyIds);
}
