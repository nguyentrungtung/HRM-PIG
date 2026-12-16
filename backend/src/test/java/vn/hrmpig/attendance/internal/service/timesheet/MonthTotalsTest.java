package vn.hrmpig.attendance.internal.service.timesheet;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import vn.hrmpig.attendance.internal.service.timesheet.TimesheetRule.OvertimeRates;
import vn.hrmpig.attendance.internal.service.timesheet.TimesheetRule.StandardDays;

/** Unit tests for {@link MonthTotals} bucket guard when rules shrink after days are stored. */
class MonthTotalsTest {

  @Test
  void ignoresOutOfRangeLateBucketIndexWhenRulesShrink() {
    // Stored day had lateBucket=3 from earlier [5, 10, 15] rule; current rule only has [10].
    DayResult day =
        new DayResult(
            "X",
            BigDecimal.ONE,
            BigDecimal.ONE,
            Map.of(),
            BigDecimal.ZERO,
            16,
            0,
            0,
            3,
            false,
            Set.of(),
            BigDecimal.ZERO);
    TimesheetRule shrunkRule =
        new TimesheetRule(
            List.of(10),
            0,
            null,
            3,
            new OvertimeRates(150, 200, 300),
            StandardDays.SHIFT_CALENDAR,
            Map.of());

    MonthTotals totals = MonthTotals.of(List.of(day), shrunkRule);

    assertThat(totals.workUnits()).isEqualByComparingTo("1");
    assertThat(totals.lateMinutes()).isEqualTo(16);
    assertThat(totals.lateCounts()).hasSize(2);
  }
}
