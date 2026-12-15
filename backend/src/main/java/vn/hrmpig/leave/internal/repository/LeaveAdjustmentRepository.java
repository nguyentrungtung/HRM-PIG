package vn.hrmpig.leave.internal.repository;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.hrmpig.leave.internal.entity.LeaveAdjustment;

/** Append-only manual leave adjustments (RLS filtered). */
public interface LeaveAdjustmentRepository extends JpaRepository<LeaveAdjustment, UUID> {

  /** Adjustments of an employee in a year, newest first. */
  List<LeaveAdjustment> findByCompanyIdAndEmployeeIdAndYearOrderByCreatedAtDesc(
      UUID companyId, UUID employeeId, int year);

  /** Adjustments of a company with this reason (TASK-036: opening balances already imported). */
  List<LeaveAdjustment> findByCompanyIdAndReason(UUID companyId, String reason);
}
