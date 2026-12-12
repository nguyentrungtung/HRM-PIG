package vn.hrmpig.workflow.internal.service;

import java.time.LocalDate;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.hrmpig.workflow.PeriodLockPort;

/** No period is ever closed until the timesheets of TASK-036 exist. */
@Component
class OpenPeriodLock implements PeriodLockPort {

  @Override
  public boolean locked(UUID companyId, LocalDate from, LocalDate to) {
    return false;
  }
}
