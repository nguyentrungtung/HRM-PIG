package vn.hrmpig.workflow.internal.repository;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import vn.hrmpig.workflow.internal.entity.LeaveBalance;

/** Leave balances visible to the caller (tenant filters + RLS). */
public interface LeaveBalanceRepository extends JpaRepository<LeaveBalance, UUID> {

  /** The balance of an employee in a year. */
  Optional<LeaveBalance> findByEmployeeIdAndYear(UUID employeeId, int year);

  /** The same, locked until commit so two deductions add up. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  Optional<LeaveBalance> findForUpdateByEmployeeIdAndYear(UUID employeeId, int year);
}
