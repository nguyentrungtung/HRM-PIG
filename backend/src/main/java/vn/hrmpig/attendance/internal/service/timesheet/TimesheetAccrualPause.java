package vn.hrmpig.attendance.internal.service.timesheet;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import vn.hrmpig.leave.LeaveAccrualPausePort;

/**
 * Months without annual-leave accrual (TASK-036 AC33): a closed timesheet in which the employee has
 * {@link MonthTotals#NO_INSURANCE_FROM} or more units of unpaid leave. Drafts do not count: the
 * month is final only once closed.
 */
@Component
@Primary
class TimesheetAccrualPause implements LeaveAccrualPausePort {

  private static final String UNPAID_SUM =
      Arrays.stream(AbsenceKind.values())
          .filter(k -> k.pay() == AbsenceKind.Pay.UNPAID)
          .map(k -> "coalesce((d.absence_units ->> '" + k.name() + "')::numeric, 0)")
          .collect(Collectors.joining(" + "));

  private final JdbcTemplate jdbc;

  TimesheetAccrualPause(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public Set<Integer> pausedMonths(UUID companyId, UUID employeeId, int year) {
    return new HashSet<>(
        jdbc.queryForList(
            "select extract(month from t.month)::int from att_timesheet t"
                + " join att_timesheet_day d on d.timesheet_id = t.id"
                + " where t.company_id = ? and t.status = 'CLOSED' and d.employee_id = ?"
                + " and extract(year from t.month) = ?"
                + " group by t.month having sum("
                + UNPAID_SUM
                + ") >= ?",
            Integer.class,
            companyId,
            employeeId,
            year,
            MonthTotals.NO_INSURANCE_FROM));
  }
}
