package vn.hrmpig.attendance.internal.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.hrmpig.attendance.internal.entity.Holiday;

/** Holidays of visible companies (RLS filtered). */
public interface HolidayRepository extends JpaRepository<Holiday, UUID> {

  /** Holidays of a company inside {@code [start, end]} ordered chronologically. */
  List<Holiday> findByCompanyIdAndHolidayDateBetweenOrderByHolidayDateAsc(
      UUID companyId, LocalDate start, LocalDate end);

  /** Checks duplicate holiday date within a company. */
  boolean existsByCompanyIdAndHolidayDateAndIdNot(
      UUID companyId, LocalDate holidayDate, UUID exceptId);
}
