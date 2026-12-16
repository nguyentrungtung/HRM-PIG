package vn.hrmpig.leave.internal.service;

import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.hrmpig.leave.LeaveAccrualPausePort;

/** No month is paused while no timesheet module says otherwise. */
@Component
class NoAccrualPause implements LeaveAccrualPausePort {

  @Override
  public Set<Integer> pausedMonths(UUID companyId, UUID employeeId, int year) {
    return Set.of();
  }
}
