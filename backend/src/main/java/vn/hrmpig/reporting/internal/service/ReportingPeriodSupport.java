package vn.hrmpig.reporting.internal.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.regex.Pattern;
import vn.hrmpig.shared.BusinessException;

/** Shared month-boundary parsing and turnover-rate rounding for reporting services. */
final class ReportingPeriodSupport {

  static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
  private static final Pattern MONTH_PATTERN = Pattern.compile("^[0-9]{4}-(0[1-9]|1[0-2])$");
  private static final int RATE_SCALE = 2;

  private ReportingPeriodSupport() {}

  static PeriodBounds resolvePeriod(Clock clock, String monthParam) {
    LocalDate today = LocalDate.now(clock.withZone(VN_ZONE));
    YearMonth currentMonth = YearMonth.from(today);
    YearMonth ym;
    if (monthParam == null || monthParam.isBlank()) {
      ym = currentMonth;
    } else {
      String trimmed = monthParam.trim();
      if (!MONTH_PATTERN.matcher(trimmed).matches()) {
        throw new BusinessException(ReportingErrorCode.INVALID_MONTH, "month must match YYYY-MM");
      }
      ym = YearMonth.parse(trimmed);
    }
    LocalDate start = ym.atDay(1);
    LocalDate end = ym.atEndOfMonth();
    LocalDate asOf = ym.isAfter(currentMonth) ? end : (today.isBefore(end) ? today : end);
    return new PeriodBounds(ym, start, end, asOf, today);
  }

  static double turnoverRatePct(long opening, long left, long closing) {
    long sum = opening + closing;
    if (sum <= 0 || left <= 0) {
      return 0.0;
    }
    return BigDecimal.valueOf(left * 200L)
        .divide(BigDecimal.valueOf(sum), RATE_SCALE, RoundingMode.HALF_UP)
        .doubleValue();
  }

  record PeriodBounds(
      YearMonth month, LocalDate start, LocalDate end, LocalDate asOf, LocalDate today) {}
}
