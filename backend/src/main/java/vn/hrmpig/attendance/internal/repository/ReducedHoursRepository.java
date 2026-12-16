package vn.hrmpig.attendance.internal.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.hrmpig.attendance.internal.entity.ReducedHours;

/** Legal reduced hours of visible companies (RLS filtered). */
public interface ReducedHoursRepository extends JpaRepository<ReducedHours, UUID> {

  /** Entries of a company, newest first. */
  List<ReducedHours> findByCompanyIdOrderByFromDateDesc(UUID companyId);

  /** Entries of a company that cover at least one day of the range. */
  @Query(
      "select r from ReducedHours r where r.companyId = :companyId"
          + " and r.fromDate <= :to and r.toDate >= :from")
  List<ReducedHours> findOverlapping(
      @Param("companyId") UUID companyId, @Param("from") LocalDate from, @Param("to") LocalDate to);
}
