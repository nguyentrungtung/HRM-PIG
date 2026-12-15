package vn.hrmpig.workflow.internal.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.stereotype.Service;
import vn.hrmpig.workflow.WorkdayCalendarPort;

/**
 * Fallback when the attendance module is not loaded: every calendar day has a morning and an
 * afternoon (TASK-036 AC25).
 */
@Service
@ConditionalOnMissingBean(WorkdayCalendarPort.class)
class CalendarDayCount implements WorkdayCalendarPort {

  private static final BigDecimal HALF = new BigDecimal("0.5");

  @Override
  public BigDecimal workingDays(
      UUID companyId, UUID employeeId, LocalDate from, Half fromHalf, LocalDate to, Half toHalf) {
    BigDecimal total = BigDecimal.ZERO;
    for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
      Half first = day.equals(from) ? fromHalf : Half.MORNING;
      Half last = day.equals(to) ? toHalf : Half.AFTERNOON;
      if (first.compareTo(last) <= 0) {
        total = total.add(first == last ? HALF : BigDecimal.ONE);
      }
    }
    return total;
  }
}
